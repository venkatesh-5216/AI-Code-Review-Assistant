package com.codereview.backend.analyzer;

import com.codereview.backend.dto.ReviewData.Finding;
import com.codereview.backend.service.SourceReader.Source;
import com.puppycrawl.tools.checkstyle.Checker;
import com.puppycrawl.tools.checkstyle.ConfigurationLoader;
import com.puppycrawl.tools.checkstyle.PropertiesExpander;
import com.puppycrawl.tools.checkstyle.api.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.springframework.stereotype.Component;
import org.xml.sax.InputSource;

@Component
public class CheckstyleAnalyzer {
    private static final int FINDING_LIMIT = 1000;
    private static final Map<String, String> SUGGESTIONS = Map.of(
            "AvoidStarImport", "Import each required type by name.",
            "UnusedImports", "Remove imports that the file does not use.",
            "NeedBraces", "Wrap the statement in braces.",
            "EmptyBlock", "Add the intended behavior or remove the empty block.",
            "TypeName", "Use a PascalCase type name.",
            "MethodName", "Use a lowerCamelCase method name.",
            "LocalVariableName", "Use a lowerCamelCase variable name.",
            "ParameterName", "Use a lowerCamelCase parameter name.",
            "FileTabCharacter", "Indent with spaces.",
            "LineLength", "Wrap the line to 120 characters.");

    public List<Finding> analyze(List<Source> sources) {
        try (var rules = getClass().getResourceAsStream("/checkstyle.xml")) {
            var config = ConfigurationLoader.loadConfiguration(new InputSource(rules),
                    new PropertiesExpander(new Properties()), ConfigurationLoader.IgnoredModulesOptions.OMIT);
            var checker = new Checker();
            var findings = new ArrayList<Finding>();
            try {
                checker.setModuleClassLoader(Checker.class.getClassLoader());
                checker.configure(config);
                for (Source source : sources) {
                    Path scratch = Files.createTempFile("codelens-", ".java");
                    try {
                        Files.writeString(scratch, source.code(), StandardCharsets.UTF_8);
                        var listener = new FindingsListener(source.path(), findings);
                        checker.addListener(listener);
                        try {
                            checker.process(List.of(scratch.toFile()));
                        } finally {
                            checker.removeListener(listener);
                        }
                    } finally {
                        Files.deleteIfExists(scratch);
                    }
                    if (findings.size() >= FINDING_LIMIT) {
                        break;
                    }
                }
                return List.copyOf(findings);
            } finally {
                checker.destroy();
            }
        } catch (IOException | CheckstyleException error) {
            throw new IllegalStateException("Checkstyle analysis could not run", error);
        }
    }

    private record FindingsListener(String path, List<Finding> findings) implements AuditListener {
        @Override public void auditStarted(AuditEvent event) {}
        @Override public void auditFinished(AuditEvent event) {}
        @Override public void fileStarted(AuditEvent event) {}
        @Override public void fileFinished(AuditEvent event) {}

        @Override
        public void addError(AuditEvent event) {
            if (findings.size() >= FINDING_LIMIT) {
                return;
            }
            String rule = event.getSourceName().replaceFirst("^.*\\.", "").replaceFirst("Check$", "");
            String severity = event.getSeverityLevel() == SeverityLevel.ERROR ? "ERROR" : "WARNING";
            findings.add(new Finding(severity, rule, event.getMessage(),
                    SUGGESTIONS.getOrDefault(rule, "Check Java syntax and the reported location."),
                    path, event.getLine() > 0 ? event.getLine() : null));
        }

        @Override
        public void addException(AuditEvent event, Throwable cause) {
            if (findings.size() < FINDING_LIMIT) {
                findings.add(new Finding("ERROR", "ParseError", "Checkstyle could not parse this file.",
                        "Correct Java syntax before reviewing this file again.", path, null));
            }
        }
    }
}
