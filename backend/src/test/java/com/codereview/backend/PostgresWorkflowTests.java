package com.codereview.backend;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.mail-from=reset@example.test", "app.openai-key=", "app.spotbugs-image="})
@EnabledIfEnvironmentVariable(named = "CODELENS_POSTGRES_TEST", matches = "true")
class PostgresWorkflowTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JavaMailSender mail;

    @Test
    void authenticatedReviewAndPasswordReset() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String password = "test-only-password";
        String newPassword = "test-only-new-password";
        String credentials = """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
        try (var client = HttpClient.newHttpClient()) {
            assertStatus(send(client, "GET", "/reviews", null, null), 401);
            assertStatus(send(client, "POST", "/auth/register", """
                    {"name":"Test user","email":"%s","password":"%s","confirmPassword":"wrong password"}
                    """.formatted(email, password), null), 400);
            assertStatus(send(client, "POST", "/auth/register",
                    credentials.replaceFirst("\\{", "{\"name\":\"Test user\","), null), 201);
            assertThat(jdbc.queryForObject("SELECT password FROM users WHERE email = ?", String.class, email))
                    .startsWith("$2").isNotEqualTo(password);
            String jwt = login(client, credentials);
            assertStatus(send(client, "GET", "/reviews/analyzers", null, null), 401);
            var configuration = send(client, "GET", "/reviews/analyzers", null, jwt);
            assertStatus(configuration, 200);
            assertThat(configuration.body()).contains("\"spotBugsConfigured\":false", "\"openAiConfigured\":false");
            assertStatus(send(client, "PATCH", "/auth/profile", "{\"name\":\"Updated name\"}", jwt), 200);
            assertThat(send(client, "GET", "/auth/profile", null, jwt).body()).contains("Updated name");

            var clean = send(client, "POST", "/reviews/paste",
                    "{\"projectName\":\"Clean\",\"fileName\":\"Clean.java\",\"code\":\"class Clean {}\"}", jwt);
            assertStatus(clean, 201);
            assertThat(clean.body()).contains("\"findingCount\":0");
            assertThat(clean.body()).contains("\"classes\":1", "\"parsedFiles\":1", "Java API reference",
                    "\"aiStatus\":\"NOT_REQUESTED\"", "\"spotbugsStatus\":\"NOT_CONFIGURED\"");

            var dirty = send(client, "POST", "/reviews/paste",
                    "{\"projectName\":\"Dirty\",\"fileName\":\"Dirty.java\",\"code\":\"import java.util.*; class Dirty {}\"}", jwt);
            assertStatus(dirty, 201);
            assertThat(dirty.body()).contains("AvoidStarImport", "Dirty.java", "\"lineNumber\":1", "WARNING");
            String reviewId = field(dirty.body(), "\"id\"\\s*:\\s*(\\d+)");
            assertStatus(send(client, "GET", "/reviews/" + reviewId, null, jwt), 200);
            var pmd = send(client, "POST", "/reviews/paste", """
                    {"projectName":"PMD example","fileName":"Example.java","aiReview":true,
                    "code":"class Example { private int unusedCounter; }"}
                    """, jwt);
            assertStatus(pmd, 201);
            assertThat(pmd.body()).contains("UnusedPrivateField", "\"analyzer\":\"PMD\"", "NOT_CONFIGURED");
            assertThat(send(client, "GET", "/reviews?q=PMD&type=PASTE", null, jwt).body())
                    .contains("PMD example").doesNotContain("Dirty");
            assertThat(send(client, "GET", "/reviews?q=PMD&type=ZIP", null, jwt).body()).isEqualTo("[]");

            String otherEmail = UUID.randomUUID() + "@example.test";
            String other = credentials.replace(email, otherEmail);
            assertStatus(send(client, "POST", "/auth/register",
                    other.replaceFirst("\\{", "{\"name\":\"Other user\","), null), 201);
            String otherJwt = login(client, other);
            assertStatus(send(client, "GET", "/reviews/" + reviewId, null, otherJwt), 404);
            assertStatus(send(client, "DELETE", "/reviews/" + reviewId, null, otherJwt), 404);
            assertStatus(send(client, "DELETE", "/reviews/" + reviewId, null, jwt), 204);
            assertStatus(send(client, "GET", "/reviews/" + reviewId, null, jwt), 404);

            assertStatus(upload(client, jwt, false, "One.java", "Two.java"), 201);
            var zip = upload(client, jwt, true, "src/Main.java", "target/Ignored.java", "README.md");
            assertStatus(zip, 201);
            assertThat(zip.body()).contains("1 Java file").doesNotContain("Ignored.java");
            assertStatus(upload(client, jwt, true, "../Escape.java"), 400);

            var mixed = upload(client, jwt, true, "src/Main.java", "tools/items.py", "web/compare.mjs",
                    ".venv/Ignored.py", "node_modules/ignored.js");
            assertStatus(mixed, 201);
            assertThat(mixed.body()).contains("1 Java, 1 Python, 1 JavaScript", "\"totalFiles\":1",
                    "MutableDefaultArgument", "\"analyzer\":\"Python AST\"", "tools/items.py",
                    "LooseEquality", "\"analyzer\":\"JavaScript AST\"", "web/compare.mjs")
                    .doesNotContain("Ignored.py", "ignored.js");
            String mixedId = field(mixed.body(), "\"id\"\\s*:\\s*(\\d+)");
            var savedMixed = send(client, "GET", "/reviews/" + mixedId, null, jwt);
            assertStatus(savedMixed, 200);
            assertThat(savedMixed.body()).contains("MutableDefaultArgument", "LooseEquality");

            var codeComparison = send(client, "POST", "/reviews/compare", """
                    {"projectName":"Security before and after","fileName":"compare.py",
                    "before":"def parse(value): return eval(value)",
                    "after":"def parse(value): return int(value)"}
                    """, jwt);
            assertStatus(codeComparison, 201);
            String baseline = field(codeComparison.body(), "\"beforeId\"\\s*:\\s*(\\d+)");
            String revised = field(codeComparison.body(), "\"afterId\"\\s*:\\s*(\\d+)");
            var baselineReport = send(client, "GET", "/reviews/" + baseline, null, jwt);
            var revisedReport = send(client, "GET", "/reviews/" + revised, null, jwt);
            assertStatus(baselineReport, 200);
            assertStatus(revisedReport, 200);
            assertThat(baselineReport.body()).contains("DynamicCodeExecution", "Security checks", "\"qualityScore\":95");
            assertThat(revisedReport.body()).contains("\"qualityScore\":100").doesNotContain("DynamicCodeExecution");
            assertStatus(send(client, "GET", "/reviews/" + baseline, null, otherJwt), 404);

            assertStatus(send(client, "POST", "/auth/logout", null, jwt), 204);
            assertStatus(send(client, "GET", "/auth/profile", null, jwt), 401);
            String oldSession = login(client, credentials);
            assertStatus(send(client, "POST", "/auth/forgot-password", "{\"email\":\"" + email + "\"}", null), 202);
            var message = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
            verify(mail, timeout(5000)).send(message.capture());
            String resetToken = field(message.getValue().getText(), "#token=([A-Za-z0-9_-]{43})");
            String reset = "{\"token\":\"" + resetToken + "\",\"password\":\"" + newPassword + "\"}";
            assertStatus(send(client, "POST", "/auth/reset-password", reset, null), 204);
            assertStatus(send(client, "POST", "/auth/reset-password", reset, null), 400);
            assertStatus(send(client, "GET", "/auth/profile", null, oldSession), 401);
            assertStatus(send(client, "POST", "/auth/login", credentials, null), 401);
            String owner = login(client, credentials.replace(password, newPassword));
            assertStatus(send(client, "GET", "/admin/overview", null, owner), 403);
            jdbc.update("UPDATE users SET administrator = true WHERE email = ?", email);
            assertStatus(send(client, "GET", "/admin/overview", null, owner), 200);
            var workspace = send(client, "POST", "/workspaces", "{\"name\":\"Shared review tests\"}", owner);
            assertStatus(workspace, 201);
            String workspaceId = field(workspace.body(), "\"id\"\\s*:\\s*(\\d+)");
            String workspacePath = "/workspaces/" + workspaceId;
            String sharedPath = workspacePath + "/reviews/" + baseline;
            assertStatus(send(client, "PUT", sharedPath, null, owner), 204);
            assertStatus(send(client, "GET", sharedPath, null, otherJwt), 404);
            var invite = send(client, "POST", workspacePath + "/invites", null, owner);
            assertStatus(invite, 200);
            String invitation = "/workspaces/join/" + field(invite.body(), "\"code\"\\s*:\\s*\"([^\"]+)\"");
            assertStatus(send(client, "POST", invitation, null, otherJwt), 200);
            assertStatus(send(client, "POST", invitation, null, otherJwt), 404);
            assertStatus(send(client, "GET", sharedPath, null, otherJwt), 200);
            assertStatus(send(client, "GET", "/reviews/" + baseline, null, otherJwt), 404);
            assertStatus(send(client, "DELETE", sharedPath, null, owner), 204);
            assertStatus(send(client, "GET", sharedPath, null, otherJwt), 404);
            assertStatus(send(client, "POST", "/reviews/" + baseline + "/email", null, owner), 204);
            assertStatus(send(client, "POST", "/reviews/" + baseline + "/email", null, owner), 409);
        }
    }

    private String login(HttpClient client, String credentials) throws Exception {
        var response = send(client, "POST", "/auth/login", credentials, null);
        assertStatus(response, 200);
        return field(response.body(), "\"accessToken\"\\s*:\\s*\"([^\"]+)\"");
    }

    private HttpResponse<String> upload(HttpClient client, String jwt, boolean zipped, String... names) throws Exception {
        String boundary = UUID.randomUUID().toString();
        var body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"projectName\"\r\n\r\nUploaded\r\n")
                .getBytes(StandardCharsets.UTF_8));
        if (zipped) {
            var bytes = new ByteArrayOutputStream();
            try (var zip = new ZipOutputStream(bytes)) {
                for (String name : names) {
                    zip.putNextEntry(new ZipEntry(name));
                    String code = name.endsWith(".py") ? "def add(value, items=[]): return items"
                            : name.endsWith(".mjs") ? "export const equal = (left, right) => left == right;"
                            : "class Example {}";
                    zip.write(code.getBytes(StandardCharsets.UTF_8));
                    zip.closeEntry();
                }
            }
            part(body, boundary, "sample.zip", bytes.toByteArray());
        } else {
            for (String name : names) {
                part(body, boundary, name, "class Example {}".getBytes(StandardCharsets.UTF_8));
            }
        }
        body.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/reviews"))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header("Authorization", "Bearer " + jwt)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static void part(ByteArrayOutputStream body, String boundary, String name, byte[] bytes) throws Exception {
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"files\"; filename=\""
                + name + "\"\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(bytes);
        body.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> send(HttpClient client, String method, String path, String body, String jwt) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api" + path));
        if (jwt != null) {
            builder.header("Authorization", "Bearer " + jwt);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        return client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void assertStatus(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).as("%s %s %s", response.request().method(), response.uri().getPath(),
                        response.statusCode() >= 400 ? response.body() : "")
                .isEqualTo(status);
    }

    private static String field(String body, String regex) {
        var matcher = Pattern.compile(regex).matcher(body);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
