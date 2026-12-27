package com.codereview.backend.service;

import com.codereview.backend.analyzer.*;
import com.codereview.backend.dto.ReviewData.*;
import com.codereview.backend.repository.ReviewRepository;
import com.codereview.backend.service.SourceReader.Submission;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.Semaphore;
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
    private final SourceMetrics metrics;
    private final AiReviewer ai;
    private final SourceDocumentation documentation;
    private final TransactionTemplate transactions;
    private final Semaphore analysisSlots = new Semaphore(2);

    public ReviewService(ReviewRepository reviews, CheckstyleAnalyzer analyzer, PmdAnalyzer pmd,
                         SpotBugsAnalyzer spotbugs, SourceMetrics metrics, AiReviewer ai,
                         SourceDocumentation documentation, TransactionTemplate transactions) {
        this.reviews = reviews;
        this.analyzer = analyzer;
        this.pmd = pmd;
        this.spotbugs = spotbugs;
        this.metrics = metrics;
        this.ai = ai;
        this.documentation = documentation;
        this.transactions = transactions;
    }

    public Detail submit(long userId, String name, Submission submission, boolean aiRequested) {
        if (!analysisSlots.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Analysis is busy. Try again shortly.");
        }
        var findings = new ArrayList<Finding>();
        Analysis analysis;
        try {
            var sources = submission.sources();
            findings.addAll(analyzer.analyze(sources));
            findings.addAll(pmd.analyze(sources));
            var bytecode = spotbugs.analyze(sources);
            findings.addAll(bytecode.findings());
            var aiResult = ai.analyze(sources, aiRequested);
            findings.addAll(aiResult.findings());
            String reference = documentation.generate(sources);
            if (aiResult.documentation() != null) {
                reference = (reference == null ? "" : reference) + "\n\n# AI documentation\n" + aiResult.documentation();
            }
            analysis = new Analysis(metrics.measure(sources), aiResult.status(), aiResult.summary(), reference,
                    bytecode.status());
        } finally {
            analysisSlots.release();
        }
        String summary = "Analysis reported %d finding(s) across %d Java file(s)."
                        .formatted(findings.size(), submission.sources().size());
        return transactions.execute(status -> {
            long id = reviews.insert(userId, name.strip(), submission.type(), summary, findings, analysis);
            return detail(userId, id);
        });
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
