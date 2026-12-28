package com.codereview.backend.analyzer;

import com.codereview.backend.dto.ReviewData.Finding;
import com.codereview.backend.service.SourceReader.Language;
import com.codereview.backend.service.SourceReader.Source;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ScriptAnalyzer {
    private final JsonMapper json;
    private final String python;
    private final String node;
    private final String typescript;

    public record Result(List<Finding> findings, String documentation) {}

    public ScriptAnalyzer(JsonMapper json, @Value("${CODELENS_PYTHON:}") String python,
                          @Value("${CODELENS_NODE:node}") String node,
                          @Value("${CODELENS_TYPESCRIPT:}") String typescript) {
        this.json = json;
        this.python = python.isBlank()
                ? (System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows") ? "python" : "python3")
                : python;
        this.node = node;
        this.typescript = typescript;
    }

    public Result analyze(Language language, List<Source> sources) {
        boolean pythonMode = language == Language.PYTHON;
        String scriptName = pythonMode ? "python.py" : "javascript.cjs";
        Path directory = null;
        Process process = null;
        try {
            directory = Files.createTempDirectory("codelens-analysis-");
            Path script = directory.resolve(scriptName);
            Path input = directory.resolve("input.json");
            Path output = directory.resolve("output.json");
            try (var resource = new ClassPathResource("analyzers/" + scriptName).getInputStream()) {
                Files.copy(resource, script);
            }
            json.writeValue(input.toFile(), sources);
            ProcessBuilder runner = pythonMode
                    ? new ProcessBuilder(python, "-I", script.toString())
                    : new ProcessBuilder(node, "--max-old-space-size=192", script.toString(), typescriptPath().toString());
            runner.environment().keySet().retainAll(List.of("PATH", "Path", "SystemRoot", "SYSTEMROOT",
                    "WINDIR", "TEMP", "TMP"));
            process = runner.redirectInput(input.toFile())
                    .redirectOutput(output.toFile())
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!process.waitFor(12, TimeUnit.SECONDS) || process.exitValue() != 0
                    || Files.size(output) > 1024 * 1024) {
                throw unavailable(language);
            }
            return json.readValue(output.toFile(), Result.class);
        } catch (IOException error) {
            throw unavailable(language);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw unavailable(language);
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            if (directory != null) {
                delete(directory.resolve(scriptName));
                delete(directory.resolve("input.json"));
                delete(directory.resolve("output.json"));
                delete(directory);
            }
        }
    }

    private Path typescriptPath() throws IOException {
        List<Path> candidates = typescript.isBlank()
                ? List.of(Path.of("../frontend/node_modules/typescript"), Path.of("frontend/node_modules/typescript"))
                : List.of(Path.of(typescript));
        return candidates.stream().filter(path -> Files.isRegularFile(path.resolve("package.json")))
                .findFirst().orElseThrow(() -> new IOException("TypeScript parser missing"))
                .toAbsolutePath().normalize();
    }

    private static void delete(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Retry at JVM shutdown if a terminating child still holds a file open.
            path.toFile().deleteOnExit();
        }
    }

    private static ResponseStatusException unavailable(Language language) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                language.label() + " analysis is unavailable. Check the analyzer runtime setup and try again.");
    }
}
