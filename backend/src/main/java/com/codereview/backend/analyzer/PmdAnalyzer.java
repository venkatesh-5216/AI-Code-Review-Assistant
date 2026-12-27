package com.codereview.backend.analyzer;

import com.codereview.backend.dto.ReviewData.Finding;
import com.codereview.backend.service.SourceReader.Source;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import net.sourceforge.pmd.PMDConfiguration;
import net.sourceforge.pmd.PmdAnalysis;
import net.sourceforge.pmd.lang.document.FileId;
import net.sourceforge.pmd.cpd.CPDConfiguration;
import net.sourceforge.pmd.cpd.CpdAnalysis;
import org.springframework.stereotype.Component;

@Component
public class PmdAnalyzer {
    public List<Finding> analyze(List<Source> sources) {
        var findings = new ArrayList<Finding>();
        var config = new PMDConfiguration();
        config.setIgnoreIncrementalAnalysis(true);
        config.setThreads(1);
        config.addRuleSet("codelens-pmd.xml");
        try (var pmd = PmdAnalysis.create(config)) {
            for (Source source : sources) {
                pmd.files().addSourceFile(FileId.fromPathLikeString(source.path()), source.code());
            }
            pmd.performAnalysisAndCollectReport().getViolations().stream().limit(1000)
                    .map(v -> new Finding(v.getRule().getPriority().getPriority() <= 2 ? "ERROR" : "WARNING",
                            v.getRule().getName(), v.getDescription(), v.getRule().getDescription().strip(),
                            v.getFileId().getOriginalPath(), v.getBeginLine(), "PMD"))
                    .forEach(findings::add);
        }
        if (sources.stream().mapToInt(source -> source.code().length()).sum() <= 512_000) {
            findDuplicates(sources, findings);
        }
        return List.copyOf(findings);
    }

    private void findDuplicates(List<Source> sources, List<Finding> findings) {
        var config = new CPDConfiguration();
        config.setMinimumTileSize(75);
        config.setSkipLexicalErrors(true);
        try (var cpd = CpdAnalysis.create(config)) {
            for (Source source : sources) {
                cpd.files().addSourceFile(FileId.fromPathLikeString(source.path()), source.code());
            }
            cpd.performAnalysis(report -> report.getMatches().stream()
                    .flatMap(match -> match.getMarkSet().stream().map(mark -> {
                        var location = mark.getLocation();
                        return new Finding("WARNING", "DuplicateCode",
                                "%d matching tokens at %d locations.".formatted(match.getTokenCount(), match.getMarkCount()),
                                "Extract the common behavior into a shared method or type.",
                                location.getFileId().getOriginalPath(), location.getStartLine(), "PMD CPD");
                    })).limit(1000).forEach(findings::add));
        } catch (IOException error) {
            throw new UncheckedIOException("PMD duplicate analysis could not close its files", error);
        }
    }
}
