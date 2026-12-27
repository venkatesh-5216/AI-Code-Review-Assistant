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

class SourceReaderTests {
    private final SourceReader sources = new SourceReader();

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
}
