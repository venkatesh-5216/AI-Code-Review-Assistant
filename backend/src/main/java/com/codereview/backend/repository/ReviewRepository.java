package com.codereview.backend.repository;

import com.codereview.backend.dto.ReviewData.*;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
@org.springframework.context.annotation.Profile("!bootstrap")
public class ReviewRepository {
    private static final String SELECT = """
            SELECT r.id, p.project_name, p.upload_type, r.created_at, r.summary, r.review_score,
                   r.metrics, r.ai_status, r.ai_summary, r.documentation, r.spotbugs_status,
                   (SELECT count(*) FROM review_findings f WHERE f.review_id = r.id) AS finding_count
            FROM reviews r JOIN projects p ON p.id = r.project_id WHERE p.user_id = ?
            """;
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    public ReviewRepository(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public long insert(long userId, String projectName, String uploadType, String summary,
                       int score, List<Finding> findings, Analysis analysis, String repository) {
        Long projectId = jdbc.queryForObject("""
                INSERT INTO projects (user_id, project_name, upload_type, repository_slug) VALUES (?, ?, ?, ?) RETURNING id
                """, Long.class, userId, projectName, uploadType, repository);
        long reviewId = jdbc.queryForObject("""
                INSERT INTO reviews (project_id, summary, review_score, metrics, ai_status, ai_summary, documentation, spotbugs_status)
                VALUES (?, ?, ?, ?::jsonb, ?, ?, ?, ?) RETURNING id
                """, Long.class, projectId, summary, score, json.writeValueAsString(analysis.metrics()),
                analysis.aiStatus(), analysis.aiSummary(), analysis.documentation(), analysis.spotbugsStatus());
        String insertFinding = """
                INSERT INTO review_findings (review_id, severity, issue, explanation, suggestion, file_name, line_number, analyzer)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        for (int start = 0; start < findings.size(); start += 100) {
            var batch = findings.subList(start, Math.min(start + 100, findings.size()));
            jdbc.batchUpdate(insertFinding, new BatchPreparedStatementSetter() {
                @Override
                public void setValues(PreparedStatement statement, int index) throws SQLException {
                    Finding finding = batch.get(index);
                    statement.setLong(1, reviewId);
                    statement.setString(2, finding.severity());
                    statement.setString(3, finding.issue());
                    statement.setString(4, finding.explanation());
                    statement.setString(5, finding.suggestion());
                    statement.setString(6, finding.fileName());
                    statement.setObject(7, finding.lineNumber(), java.sql.Types.INTEGER);
                    statement.setString(8, finding.analyzer());
                }

                @Override
                public int getBatchSize() {
                    return batch.size();
                }
            });
        }
        return reviewId;
    }

    public List<Summary> recent(long userId, String query, String type, int page) {
        return jdbc.query(SELECT + """
                 AND strpos(lower(p.project_name), lower(?)) > 0
                 AND (? = '' OR p.upload_type = ?)
                 ORDER BY r.created_at DESC, r.id DESC LIMIT 50 OFFSET ?
                """, this::summary, userId, query, type, type, (long) page * 50);
    }

    public boolean delete(long userId, long reviewId) {
        return jdbc.update("""
                DELETE FROM projects p USING reviews r
                WHERE p.id = r.project_id AND p.user_id = ? AND r.id = ?
                """, userId, reviewId) != 0;
    }

    public Optional<Detail> detail(long userId, long reviewId) {
        var reports = jdbc.query(SELECT + " AND r.id = ?", (row, index) -> {
            String metrics = row.getString("metrics");
            var analysis = new Analysis(metrics == null ? null : json.readValue(metrics, Metrics.class),
                    row.getString("ai_status"), row.getString("ai_summary"), row.getString("documentation"),
                    row.getString("spotbugs_status"));
            return new Detail(summary(row, index), List.of(), analysis);
        }, userId, reviewId);
        return reports.stream().findFirst()
                .map(report -> new Detail(report.review(), jdbc.query("""
                        SELECT f.* FROM review_findings f JOIN reviews r ON r.id = f.review_id
                        JOIN projects p ON p.id = r.project_id
                        WHERE p.user_id = ? AND r.id = ? ORDER BY f.file_name, f.line_number, f.id
                        """, (row, index) -> new Finding(row.getString("severity"), row.getString("issue"),
                        row.getString("explanation"), row.getString("suggestion"), row.getString("file_name"),
                        row.getObject("line_number", Integer.class), row.getString("analyzer")), userId, reviewId),
                        report.analysis()));
    }

    private Summary summary(ResultSet row, int index) throws SQLException {
        return new Summary(row.getLong("id"), row.getString("project_name"), row.getString("upload_type"),
                row.getTimestamp("created_at").toInstant(), row.getString("summary"), row.getLong("finding_count"),
                row.getObject("review_score", Integer.class));
    }
}
