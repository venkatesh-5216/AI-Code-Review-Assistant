package com.codereview.backend.service;

import com.codereview.backend.dto.AuthRequests.*;
import com.codereview.backend.entity.User;
import com.codereview.backend.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@org.springframework.context.annotation.Profile("!bootstrap")
public class AuthService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(AuthService.class);
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final BCryptPasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final JavaMailSender mail;
    private final Executor executor;
    private final String frontendUrl;
    private final String sender;
    private final String dummyHash;

    public AuthService(UserRepository users, JdbcTemplate jdbc, BCryptPasswordEncoder passwords,
                       JwtEncoder encoder, ObjectProvider<JavaMailSender> mail,
                       @Qualifier("applicationTaskExecutor") Executor executor,
                       @Value("${app.frontend-url}") String frontendUrl,
                       @Value("${app.mail-from}") String sender) {
        this.users = users;
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.encoder = encoder;
        this.mail = mail.getIfAvailable();
        this.executor = executor;
        this.frontendUrl = frontendUrl;
        this.sender = sender;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public Profile register(Register request) {
        confirmPassword(request.password(), request.confirmPassword());
        String hash = passwords.encode(validPassword(request.password()));
        try {
            return profile(users.saveAndFlush(new User(request.name().strip(), normalize(request.email()), hash)));
        } catch (DataIntegrityViolationException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
    }

    @Transactional
    public Session login(Login request) {
        String password = validPassword(request.password());
        User user = users.lockByEmail(normalize(request.email())).orElse(null);
        if (!passwords.matches(password, user == null ? dummyHash : user.passwordHash()) || user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        Instant now = Instant.now();
        Instant expires = now.plus(30, ChronoUnit.MINUTES);
        UUID id = UUID.randomUUID();
        jdbc.update("DELETE FROM auth_sessions WHERE user_id = ? AND expires_at <= now()", user.id());
        jdbc.update("INSERT INTO auth_sessions (id, user_id, expires_at) VALUES (?, ?, ?)",
                id, user.id(), java.sql.Timestamp.from(expires));
        var claims = JwtClaimsSet.builder().issuer("codelens-api").subject(Long.toString(user.id()))
                .id(id.toString()).issuedAt(now).expiresAt(expires).build();
        String token = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new Session(token, profile(user));
    }

    public void logout(Jwt jwt) {
        jdbc.update("DELETE FROM auth_sessions WHERE id = ? AND user_id = ?",
                UUID.fromString(jwt.getId()), userId(jwt));
    }

    @Transactional(readOnly = true)
    public Profile profile(Jwt jwt) {
        return profile(users.findById(userId(jwt)).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED)));
    }

    @Transactional
    public Profile update(Jwt jwt, ProfileUpdate request) {
        User user = users.lockById(userId(jwt)).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        user.rename(request.name().strip());
        return profile(user);
    }

    @Transactional
    public void forgot(Forgot request) {
        if (mail == null || sender.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Password reset delivery is unavailable");
        }
        users.lockByEmail(normalize(request.email())).ifPresent(user -> {
            byte[] random = new byte[32];
            RANDOM.nextBytes(random);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
            jdbc.update("DELETE FROM password_reset_tokens WHERE user_id = ? AND expires_at <= now()", user.id());
            jdbc.update("""
                    INSERT INTO password_reset_tokens (digest, user_id, expires_at)
                    VALUES (?, ?, now() + interval '20 minutes')
                    """, digest(token), user.id());
            String recipient = user.email();
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            try {
                                executor.execute(() -> deliverReset(recipient, token));
                            } catch (RuntimeException error) {
                                LOG.warn("Could not queue password reset email");
                            }
                        }
                    });
        });
    }

    private void deliverReset(String recipient, String token) {
        var message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(recipient);
        message.setSubject("Reset your AI Code Review Assistant password");
        message.setText("Open this link within 20 minutes to reset your password:\n"
                + frontendUrl.replaceFirst("/+$", "") + "/reset-password#token=" + token);
        try {
            mail.send(message);
        } catch (RuntimeException error) {
            LOG.warn("Password reset email delivery failed");
        }
    }

    @Transactional
    public void reset(Reset request) {
        confirmPassword(request.password(), request.confirmPassword());
        String hash = passwords.encode(validPassword(request.password()));
        String digest = digest(request.token());
        var owners = jdbc.queryForList(
                "SELECT user_id FROM password_reset_tokens WHERE digest = ? AND expires_at > now()",
                Long.class, digest);
        if (owners.isEmpty()) {
            throw invalidReset();
        }
        User user = users.lockById(owners.getFirst()).orElseThrow(AuthService::invalidReset);
        if (jdbc.update("DELETE FROM password_reset_tokens WHERE digest = ? AND expires_at > now()", digest) != 1) {
            throw invalidReset();
        }
        jdbc.update("DELETE FROM password_reset_tokens WHERE user_id = ?", user.id());
        jdbc.update("DELETE FROM auth_sessions WHERE user_id = ?", user.id());
        user.changePassword(hash);
    }

    public static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }

    private static Profile profile(User user) {
        return new Profile(user.id(), user.name(), user.email());
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static void confirmPassword(String password, String confirmation) {
        if (confirmation != null && !password.equals(confirmation)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Passwords do not match");
        }
    }

    private static String validPassword(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must fit in 72 UTF-8 bytes");
        }
        return password;
    }

    private static ResponseStatusException invalidReset() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reset link is invalid or expired");
    }

    private static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }
}
