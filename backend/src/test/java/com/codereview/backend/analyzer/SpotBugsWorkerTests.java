package com.codereview.backend.analyzer;

import com.codereview.backend.service.SourceReader.Source;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "CODELENS_TEST_SPOTBUGS_IMAGE", matches = ".+")
class SpotBugsWorkerTests {
    private final SpotBugsAnalyzer worker = new SpotBugsAnalyzer(System.getenv("CODELENS_TEST_SPOTBUGS_IMAGE"));

    @Test
    void compilesInWorkerAndReturnsOriginalPathAndLine() {
        var result = worker.analyze(List.of(new Source("src/NullDereference.java", """
                class NullDereference {
                    String format() {
                        Object value = null;
                        return value.toString();
                    }
                }
                """)));

        assertThat(result.status()).isEqualTo("COMPLETE");
        assertThat(result.findings()).anySatisfy(finding -> {
            assertThat(finding.analyzer()).isEqualTo("SpotBugs");
            assertThat(finding.issue()).isEqualTo("NP_ALWAYS_NULL");
            assertThat(finding.fileName()).isEqualTo("src/NullDereference.java");
            assertThat(finding.lineNumber()).isEqualTo(4);
        });
    }

    @Test
    void reportsCompilationFailureWithCompilerLocation() {
        var result = worker.analyze(List.of(new Source("src/Broken.java", "class Broken {")));

        assertThat(result.status()).isEqualTo("COMPILATION_FAILED");
        assertThat(result.findings()).anySatisfy(finding -> {
            assertThat(finding.analyzer()).isEqualTo("Java compiler");
            assertThat(finding.fileName()).isEqualTo("src/Broken.java");
            assertThat(finding.lineNumber()).isEqualTo(1);
        });
    }
}
