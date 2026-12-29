package com.codereview.backend.service;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Component
public class SourceReader {
    private static final int FILE_LIMIT = 256 * 1024;
    static final int TOTAL_LIMIT = 8 * 1024 * 1024;
    private static final int ENTRY_LIMIT = 512;
    private static final int SOURCE_LIMIT = 100;
    private static final Set<String> IGNORED = Set.of(".git", ".idea", ".gradle", ".mvn",
            "__macosx", "node_modules", "target", "build", "out", "vendor", ".settings",
            ".venv", "venv", "__pycache__");
    public enum Language {
        JAVA("Java"), PYTHON("Python"), JAVASCRIPT("JavaScript");

        private final String label;

        Language(String label) { this.label = label; }

        public String label() { return label; }

        static Language fromPath(String path) {
            String file = path.toLowerCase(Locale.ROOT);
            if (file.endsWith(".java")) return JAVA;
            if (file.endsWith(".py")) return PYTHON;
            if (file.endsWith(".js") || file.endsWith(".mjs") || file.endsWith(".cjs")) return JAVASCRIPT;
            return null;
        }
    }

    public record Source(String path, String code) {
        public Language language() { return Language.fromPath(path); }
    }
    public record Submission(String type, List<Source> sources) {}

    public Submission paste(String name, String code) {
        String path = safePath(name);
        if (path.contains("/") || Language.fromPath(path) == null) {
            throw invalid("Use a filename ending in .java, .py, .js, .mjs or .cjs");
        }
        return new Submission("PASTE", List.of(source(path, code.getBytes(StandardCharsets.UTF_8))));
    }

    public Submission files(List<MultipartFile> files) {
        if (files.isEmpty() || files.size() > SOURCE_LIMIT) {
            throw invalid("Select between 1 and 100 source files, or one ZIP");
        }
        try {
            if (files.size() == 1 && Optional.ofNullable(files.getFirst().getOriginalFilename())
                    .orElse("").toLowerCase(Locale.ROOT).endsWith(".zip")) {
                var file = files.getFirst();
                if (file.getSize() > TOTAL_LIMIT) throw invalid("ZIP exceeds 8 MiB");
                return new Submission("ZIP", archive(file.getInputStream(), false));
            }
            Map<String, Source> result = new LinkedHashMap<>();
            long total = 0;
            for (MultipartFile file : files) {
                String name = safePath(file.getOriginalFilename());
                if (name.contains("/") || Language.fromPath(name) == null) {
                    throw invalid("Upload Java, Python or JavaScript files, or one ZIP");
                }
                try (InputStream stream = file.getInputStream()) {
                    byte[] data = stream.readNBytes(FILE_LIMIT + 1);
                    total += data.length;
                    if (total > TOTAL_LIMIT) {
                        throw invalid("Combined source size exceeds 8 MiB");
                    }
                    add(result, source(name, data));
                }
            }
            return new Submission("FILES", List.copyOf(result.values()));
        } catch (IOException error) {
            throw invalid("The upload could not be read as source text or a valid ZIP");
        }
    }

    public Submission github(byte[] data) {
        if (data.length > TOTAL_LIMIT) throw invalid("GitHub archive exceeds 8 MiB");
        try {
            return new Submission("GITHUB", archive(new ByteArrayInputStream(data), true));
        } catch (IOException error) {
            throw invalid("GitHub did not provide a readable ZIP archive");
        }
    }

    private List<Source> archive(InputStream input, boolean stripRoot) throws IOException {
        Map<String, Source> result = new LinkedHashMap<>();
        long total = 0;
        int count = 0;
        try (var zip = new ZipInputStream(input, StandardCharsets.UTF_8)) {
            byte[] discardBuffer = new byte[8192];
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > ENTRY_LIMIT) {
                    throw invalid("ZIP contains more than 512 entries");
                }
                String name = safePath(entry.getName());
                int root = name.indexOf('/');
                if (stripRoot && root >= 0) name = name.substring(root + 1);
                boolean retain = !entry.isDirectory() && Language.fromPath(name) != null && Arrays.stream(name.split("/"))
                        .map(part -> part.toLowerCase(Locale.ROOT)).noneMatch(IGNORED::contains);
                int remaining = (int) (TOTAL_LIMIT - total);
                if (retain) {
                    byte[] data = zip.readNBytes(Math.min(FILE_LIMIT, remaining) + 1);
                    if (data.length > remaining || data.length > FILE_LIMIT) {
                        throw invalid("ZIP exceeds expanded size limits");
                    }
                    total += data.length;
                    if (result.size() == SOURCE_LIMIT) {
                        throw invalid("ZIP contains more than 100 supported source files");
                    }
                    add(result, source(name, data));
                } else {
                    total += discard(zip, discardBuffer, remaining);
                }
                zip.closeEntry();
            }
        } catch (IllegalArgumentException invalidEncoding) {
            throw invalid("ZIP entry names must use UTF-8");
        }
        if (result.isEmpty()) {
            throw invalid("ZIP contains no Java, Python or JavaScript sources");
        }
        return List.copyOf(result.values());
    }

    private static int discard(ZipInputStream zip, byte[] buffer, int limit) throws IOException {
        int discarded = 0;
        while (true) {
            int read = zip.read(buffer, 0, Math.min(buffer.length, limit - discarded + 1));
            if (read == -1) {
                return discarded;
            }
            discarded += read;
            if (discarded > limit) {
                throw invalid("ZIP exceeds expanded size limits");
            }
        }
    }

    private static void add(Map<String, Source> sources, Source source) {
        if (sources.putIfAbsent(source.path().toLowerCase(Locale.ROOT), source) != null) {
            throw invalid("Duplicate source path");
        }
    }

    private static Source source(String path, byte[] data) {
        if (data.length > FILE_LIMIT) {
            throw invalid("A source file exceeds 256 KiB");
        }
        try {
            String code = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
            if (code.startsWith("\uFEFF")) {
                code = code.substring(1);
            }
            if (code.isBlank() || code.indexOf(0) >= 0) {
                throw invalid("Source must contain non-empty UTF-8 text");
            }
            return new Source(path, code);
        } catch (CharacterCodingException error) {
            throw invalid("Source must use UTF-8");
        }
    }

    private static String safePath(String name) {
        if (name == null || name.isBlank() || name.length() > 512 || name.startsWith("/")
                || name.contains("\\") || name.contains(":") || name.chars().anyMatch(Character::isISOControl)) {
            throw invalid("Invalid source path");
        }
        String path = name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
        if (Arrays.stream(path.split("/", -1)).anyMatch(part ->
                part.isBlank() || part.equals(".") || part.equals(".."))) {
            throw invalid("Invalid source path");
        }
        return path;
    }

    private static ResponseStatusException invalid(String detail) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, detail);
    }
}
