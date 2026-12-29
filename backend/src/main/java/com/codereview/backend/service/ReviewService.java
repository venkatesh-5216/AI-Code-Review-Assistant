package com.codereview.backend.service;

import com.codereview.backend.analyzer.*;
import com.codereview.backend.dto.ReviewData.*;
import com.codereview.backend.repository.ReviewRepository;
import com.codereview.backend.service.SourceReader.Language;
import com.codereview.backend.service.SourceReader.Submission;
import java.util.List;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
@org.springframework.context.annotation.Profile("!bootstrap")
public class ReviewService {
    private final ReviewRepository reviews;
    private final CheckstyleAnalyzer analyzer;
    private final PmdAnalyzer pmd;
    private final SpotBugsAnalyzer spotbugs;
    private final JavaStructureAnalyzer structure;
    private final AiReviewer ai;
    private final SourceDocumentation documentation;
    private final ScriptAnalyzer scripts;
    private final TransactionTemplate transactions;
    private final Semaphore analysisSlots = new Semaphore(2);

    public ReviewService(ReviewRepository reviews, CheckstyleAnalyzer analyzer, PmdAnalyzer pmd,
                         SpotBugsAnalyzer spotbugs, JavaStructureAnalyzer structure, AiReviewer ai,
                         SourceDocumentation documentation, ScriptAnalyzer scripts, TransactionTemplate transactions) {
        this.reviews = reviews;
        this.analyzer = analyzer;
        this.pmd = pmd;
        this.spotbugs = spotbugs;
        this.structure = structure;
        this.ai = ai;
        this.documentation = documentation;
        this.scripts = scripts;
        this.transactions = transactions;
    }

    public Detail submit(long userId, String name, Submission submission, boolean aiRequested) {
        return submit(userId, name, submission, aiRequested, null);
    }

    public Detail submit(long userId, String name, Submission submission, boolean aiRequested, String repository) {
        var result = analyze(submission, aiRequested);
        return transactions.execute(status -> detail(userId, persist(userId, name.strip(), submission, result, repository)));
    }

    public Comparison compare(long userId, String name, Submission before, Submission after) {
        var baseline = analyze(before, false);
        var revised = analyze(after, false);
        String project = name.strip();
        return transactions.execute(status -> new Comparison(
                persist(userId, project + " (before)", before, baseline, null),
                persist(userId, project + " (after)", after, revised, null)));
    }

    private record Result(String summary, List<Finding> findings, Analysis analysis) {}

    private Result analyze(Submission submission, boolean aiRequested) {
        var byLanguage = submission.sources().stream().collect(Collectors.groupingBy(source -> source.language()));
        if (!analysisSlots.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Analysis is busy. Try again shortly.");
        }
        var findings = new ArrayList<Finding>();
        Analysis analysis;
        try {
            var sources = submission.sources();
            var java = byLanguage.getOrDefault(Language.JAVA, List.of());
            var reference = new ArrayList<String>();
            Metrics javaMetrics = null;
            String spotbugsStatus = null;
            if (!java.isEmpty()) {
                findings.addAll(analyzer.analyze(java));
                findings.addAll(pmd.analyze(java));
                var bytecode = spotbugs.analyze(java);
                findings.addAll(bytecode.findings());
                spotbugsStatus = bytecode.status();
                var structured = structure.analyze(java);
                javaMetrics = structured.metrics();
                findings.addAll(structured.securityFindings());
                String javaReference = documentation.generate(java);
                if (javaReference != null) reference.add(javaReference);
            }
            for (Language language : List.of(Language.PYTHON, Language.JAVASCRIPT)) {
                var files = byLanguage.get(language);
                if (files == null) continue;
                var result = scripts.analyze(language, files);
                findings.addAll(result.findings());
                if (!result.documentation().isBlank()) reference.add("# " + language.label() + "\n" + result.documentation());
            }
            var aiResult = ai.analyze(sources, aiRequested);
            findings.addAll(aiResult.findings());
            if (aiResult.documentation() != null) {
                reference.add("# AI documentation\n" + aiResult.documentation());
            }
            analysis = new Analysis(javaMetrics, aiResult.status(), aiResult.summary(),
                    reference.isEmpty() ? null : String.join("\n\n", reference), spotbugsStatus);
        } finally {
            analysisSlots.release();
        }
        String summary;
        if (byLanguage.size() == 1 && byLanguage.containsKey(Language.JAVA)) {
            summary = "Analysis reported %d finding(s) across %d Java file(s)."
                    .formatted(findings.size(), submission.sources().size());
        } else {
            String languages = Arrays.stream(Language.values()).filter(byLanguage::containsKey)
                    .map(language -> "%d %s".formatted(byLanguage.get(language).size(), language.label()))
                    .collect(Collectors.joining(", "));
            summary = "Analysis reported %d finding(s) across %d file(s) (%s)."
                    .formatted(findings.size(), submission.sources().size(), languages);
        }
        return new Result(summary, findings, analysis);
    }

    private long persist(long userId, String name, Submission submission, Result result, String repository) {
        int penalty = result.findings().stream().mapToInt(finding -> switch (finding.severity()) {
            case "ERROR" -> 12;
            case "WARNING" -> 5;
            case "INFO" -> 1;
            default -> 0;
        }).sum();
        return reviews.insert(userId, name, submission.type(), result.summary(), Math.max(0, 100 - penalty),
                result.findings(), result.analysis(), repository);
    }

    public AnalyzerConfiguration analyzerConfiguration() {
        return new AnalyzerConfiguration(spotbugs.configured(), ai.configured());
    }

    public List<Summary> recent(long userId, String query, String type, int page) {
        return reviews.recent(userId, query.strip(), type, page);
    }

    public void delete(long userId, long id) {
        if (!reviews.delete(userId, id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found");
        }
    }

    public Detail detail(long userId, long id) {
        return reviews.detail(userId, id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found"));
    }
}
