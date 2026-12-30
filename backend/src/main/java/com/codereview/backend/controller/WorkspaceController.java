package com.codereview.backend.controller;

import com.codereview.backend.dto.ReviewData.Detail;
import com.codereview.backend.repository.ReviewRepository;
import com.codereview.backend.service.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("!bootstrap")
@RequestMapping("/api")
public class WorkspaceController {
    private final JdbcTemplate jdbc;
    private final ReviewRepository reviews;

    public WorkspaceController(JdbcTemplate jdbc, ReviewRepository reviews) {
        this.jdbc = jdbc;
        this.reviews = reviews;
    }

    public record Workspace(long id, String name, boolean owner) {}
    public record Name(@NotBlank @Size(max = 100) String name) {}

    @GetMapping("/workspaces")
    public List<Workspace> workspaces(@AuthenticationPrincipal Jwt jwt) {
        long user = AuthService.userId(jwt);
        return jdbc.query("""
                SELECT w.id, w.name, w.owner_id = ? AS owner
                FROM workspaces w WHERE w.owner_id = ? OR EXISTS (
                    SELECT 1 FROM workspace_members m WHERE m.workspace_id = w.id AND m.user_id = ?
                ) ORDER BY w.name, w.id
                """, (row, index) -> new Workspace(row.getLong(1), row.getString(2), row.getBoolean(3)), user, user, user);
    }

    @PostMapping("/workspaces")
    @ResponseStatus(HttpStatus.CREATED)
    public Workspace create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Name request) {
        String name = request.name().strip();
        Long id = jdbc.queryForObject("INSERT INTO workspaces (owner_id, name) VALUES (?, ?) RETURNING id",
                Long.class, AuthService.userId(jwt), name);
        return new Workspace(id, name, true);
    }

    @PostMapping("/workspaces/{id}/invites")
    @Transactional
    public Map<String, UUID> invite(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        long user = AuthService.userId(jwt);
        UUID code = UUID.randomUUID();
        int inserted = jdbc.update("""
                INSERT INTO workspace_invites (code, workspace_id, expires_at)
                SELECT ?, id, now() + interval '1 day' FROM workspaces WHERE id = ? AND owner_id = ?
                """, code, id, user);
        requireChange(inserted);
        jdbc.update("DELETE FROM workspace_invites WHERE workspace_id = ? AND expires_at <= now()", id);
        return Map.of("code", code);
    }

    @PostMapping("/workspaces/join/{code}")
    @Transactional
    public Map<String, Long> join(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID code) {
        var matches = jdbc.queryForList("""
                DELETE FROM workspace_invites WHERE code = ? AND expires_at > now() RETURNING workspace_id
                """, Long.class, code);
        if (matches.isEmpty()) throw missing();
        long workspace = matches.getFirst();
        long user = AuthService.userId(jwt);
        jdbc.update("""
                INSERT INTO workspace_members (workspace_id, user_id)
                SELECT id, ? FROM workspaces WHERE id = ? AND owner_id <> ? ON CONFLICT DO NOTHING
                """, user, workspace, user);
        return Map.of("id", workspace);
    }

    @GetMapping("/workspaces/{id}/members")
    public List<Map<String, Object>> members(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        long user = AuthService.userId(jwt);
        return jdbc.queryForList("""
                SELECT u.id, u.name FROM workspace_members m JOIN users u ON u.id = m.user_id
                JOIN workspaces w ON w.id = m.workspace_id WHERE w.id = ? AND w.owner_id = ? ORDER BY u.name
                """, id, user);
    }

    @DeleteMapping("/workspaces/{id}/members/{member}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable long member) {
        long user = AuthService.userId(jwt);
        requireChange(jdbc.update("""
                DELETE FROM workspace_members m USING workspaces w WHERE m.workspace_id = w.id
                AND w.id = ? AND m.user_id = ? AND (w.owner_id = ? OR m.user_id = ?)
                """, id, member, user, user));
    }

    @PutMapping("/workspaces/{id}/reviews/{review}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void share(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable long review) {
        long user = AuthService.userId(jwt);
        requireChange(jdbc.update("""
                INSERT INTO workspace_reviews (workspace_id, review_id)
                SELECT w.id, r.id FROM workspaces w CROSS JOIN reviews r JOIN projects p ON p.id = r.project_id
                WHERE w.id = ? AND r.id = ? AND w.owner_id = ? AND p.user_id = ?
                ON CONFLICT (workspace_id, review_id) DO UPDATE SET review_id = EXCLUDED.review_id
                """, id, review, user, user));
    }

    @DeleteMapping("/workspaces/{id}/reviews/{review}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unshare(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable long review) {
        requireChange(jdbc.update("""
                DELETE FROM workspace_reviews wr USING workspaces w WHERE w.id = wr.workspace_id
                AND w.id = ? AND wr.review_id = ? AND w.owner_id = ?
                """, id, review, AuthService.userId(jwt)));
    }

    @GetMapping("/workspaces/{id}/reviews")
    public List<Map<String, Object>> shared(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        long user = AuthService.userId(jwt);
        return jdbc.queryForList("""
                SELECT r.id, p.project_name AS name, r.review_score AS score
                FROM workspace_reviews wr JOIN workspaces w ON w.id = wr.workspace_id
                JOIN reviews r ON r.id = wr.review_id JOIN projects p ON p.id = r.project_id
                WHERE w.id = ? AND (w.owner_id = ? OR EXISTS (
                  SELECT 1 FROM workspace_members m WHERE m.workspace_id = w.id AND m.user_id = ?
                )) ORDER BY r.created_at DESC, r.id DESC
                """, id, user, user);
    }

    @GetMapping("/workspaces/{id}/reviews/{review}")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Detail sharedDetail(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable long review) {
        long user = AuthService.userId(jwt);
        var owners = jdbc.queryForList("""
                SELECT w.owner_id FROM workspace_reviews wr JOIN workspaces w ON w.id = wr.workspace_id
                WHERE w.id = ? AND wr.review_id = ? AND (w.owner_id = ? OR EXISTS (
                  SELECT 1 FROM workspace_members m WHERE m.workspace_id = w.id AND m.user_id = ?
                ))
                """, Long.class, id, review, user, user);
        if (owners.isEmpty()) throw missing();
        return reviews.detail(owners.getFirst(), review).orElseThrow(WorkspaceController::missing);
    }

    @GetMapping("/admin/overview")
    public Map<String, Object> admin(@AuthenticationPrincipal Jwt jwt) {
        var result = jdbc.queryForList("""
                SELECT (SELECT count(*) FROM users) AS users, (SELECT count(*) FROM reviews) AS reviews,
                       (SELECT count(*) FROM workspace_members) AS memberships,
                       (SELECT count(*) FROM workspaces) AS workspaces
                WHERE EXISTS (SELECT 1 FROM users WHERE id = ? AND administrator)
                """, AuthService.userId(jwt));
        if (result.isEmpty()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access is required");
        return result.getFirst();
    }

    @GetMapping("/repository-analytics")
    public List<Map<String, Object>> analytics(@AuthenticationPrincipal Jwt jwt) {
        return jdbc.queryForList("""
                SELECT p.repository_slug AS repository, count(*) AS reviews,
                       round(avg(r.review_score)) AS average, max(r.created_at) AS latest
                FROM projects p JOIN reviews r ON r.project_id = p.id
                WHERE p.user_id = ? AND p.repository_slug IS NOT NULL
                GROUP BY p.repository_slug ORDER BY latest DESC LIMIT 50
                """, AuthService.userId(jwt));
    }

    private static void requireChange(int rows) {
        if (rows == 0) throw missing();
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace, invitation, or shared review not found");
    }
}
