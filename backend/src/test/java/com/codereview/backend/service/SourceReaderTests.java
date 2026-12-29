package com.codereview.backend.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

class SourceReaderTests {
    private final SourceReader sources = new SourceReader();

    @Test
    void acceptsMixedLanguageUploadsAndPreservesFileNames() {
        var submission = sources.files(List.of(
                file("Main.java", "class Main {}"),
                file("script.py", "def main(): pass"),
                file("module.MJS", "export const value = 1;")));

        assertThat(submission.sources().stream().map(SourceReader.Source::language).toList())
                .containsExactly(SourceReader.Language.JAVA, SourceReader.Language.PYTHON, SourceReader.Language.JAVASCRIPT);
        assertThat(submission.sources().stream().map(SourceReader.Source::path).toList())
                .containsExactly("Main.java", "script.py", "module.MJS");
    }

    @Test
    void rejectsUnsupportedLanguageForPaste() {
        assertThatThrownBy(() -> sources.paste("notes.txt", "Some text"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("filename");
    }

    @Test
    void removesTheCommitSpecificRootFromGithubArchivePaths() throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("example-project-00deadbeef/src/main.py"));
            zip.write("def main(): pass".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("example-project-00deadbeef/.venv/ignore.py"));
            zip.write("ignored".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }

        var submission = sources.github(bytes.toByteArray());
        assertThat(submission.type()).isEqualTo("GITHUB");
        assertThat(submission.sources().stream().map(SourceReader.Source::path).toList()).containsExactly("src/main.py");
    }

    @Test
    void rejectsOversizedJavaSource() {
        var file = new MockMultipartFile("files", "Large.java", "text/plain", new byte[256 * 1024 + 1]);
        assertThatThrownBy(() -> sources.files(List.of(file)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("256 KiB");
    }

    @Test
    void countsSkippedEntriesAgainstArchiveExpansionLimit() throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("Main.java"));
            zip.write("class Main {}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("target/generated.txt"));
            byte[] chunk = new byte[64 * 1024];
            for (int i = 0; i < 128; i++) zip.write(chunk);
            zip.closeEntry();
        }
        var archive = new MockMultipartFile("files", "Project.zip", "application/zip", bytes.toByteArray());

        assertThatThrownBy(() -> sources.files(List.of(archive)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("expanded size");
    }

    @Test
    void rejectsInvalidUtf8() {
        var file = new MockMultipartFile("files", "Broken.java", "text/plain", new byte[]{(byte) 0xFF});
        assertThatThrownBy(() -> sources.files(List.of(file)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("UTF-8");
    }

    private static MockMultipartFile file(String name, String content) {
        return new MockMultipartFile("files", name, "text/plain", content.getBytes(StandardCharsets.UTF_8));
    }
}
