package com.codereview.backend.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;

public final class ReviewData {
    private ReviewData() {}

    public record Paste(@NotBlank @Size(max = 120) String projectName,
                        @NotBlank @Size(max = 120) String fileName,
                        @NotBlank @Size(max = 262144) String code, Boolean aiReview) {}
    public record Github(@NotBlank @Size(max = 120) String projectName,
                         @NotBlank @Size(max = 200) String repository, Boolean aiReview) {}
    public record CompareCode(@NotBlank @Size(max = 110) String projectName,
                              @NotBlank @Size(max = 120) String fileName,
                              @NotBlank @Size(max = 262144) String before,
                              @NotBlank @Size(max = 262144) String after) {}
    public record Comparison(long beforeId, long afterId) {}
    public record AnalyzerConfiguration(boolean spotBugsConfigured, boolean openAiConfigured) {}
    public record Finding(String severity, String issue, String explanation, String suggestion,
                          String fileName, Integer lineNumber, String analyzer) {
        public Finding(String severity, String issue, String explanation, String suggestion,
                       String fileName, Integer lineNumber) {
            this(severity, issue, explanation, suggestion, fileName, lineNumber, "Checkstyle");
        }
    }
    public record Metrics(int classes, int methods, int cyclomaticComplexity, int linesOfCode,
                          double averageMethodLength, Integer maintainabilityIndex,
                          int parsedFiles, int totalFiles) {}
    public record Analysis(Metrics metrics, String aiStatus, String aiSummary, String documentation,
                           String spotbugsStatus) {}
    public record Summary(long id, String projectName, String uploadType, Instant createdAt,
                          String summary, long findingCount, Integer qualityScore) {}
    public record Detail(Summary review, List<Finding> findings, Analysis analysis) {}
}
