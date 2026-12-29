package com.codereview.backend.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("!bootstrap")
public class ReviewNotifications {
    private final JdbcTemplate jdbc;
    private final JavaMailSender mail;
    private final String from;
    private final String frontend;

    public ReviewNotifications(JdbcTemplate jdbc, ObjectProvider<JavaMailSender> mail,
                               @Value("${app.mail-from:}") String from, @Value("${app.frontend-url}") String frontend) {
        this.jdbc = jdbc;
        this.mail = mail.getIfAvailable();
        this.from = from;
        this.frontend = frontend.replaceFirst("/+$", "");
    }

    @Transactional
    public void send(long user, long review) {
        if (mail == null || from.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Review email is unavailable until SMTP is configured");
        }
        String email = jdbc.queryForObject("SELECT email FROM users WHERE id = ? FOR UPDATE", String.class, user);
        int changed = jdbc.update("""
                UPDATE reviews r SET notification_sent_at = now() FROM projects p
                WHERE r.id = ? AND p.id = r.project_id AND p.user_id = ? AND r.notification_sent_at IS NULL
                AND NOT EXISTS (
                    SELECT 1 FROM reviews sent JOIN projects owner ON owner.id = sent.project_id
                    WHERE owner.user_id = p.user_id AND sent.notification_sent_at > now() - interval '10 minutes'
                )
                """, review, user);
        if (changed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Review email is unavailable for this report or was sent recently");
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("Your Code Review Assistant report");
        message.setText("Sign in to open your review report:\n" + frontend + "/reviews/" + review);
        try {
            mail.send(message);
        } catch (MailException error) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Email delivery failed. Try again later.");
        }
    }
}
