package com.codereview.backend.analyzer;

import com.codereview.backend.dto.ReviewData.Finding;
import com.codereview.backend.service.SourceReader.Source;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

@Component
public class SpotBugsAnalyzer {
    private static final Pattern COMPILER_ERROR = Pattern.compile(
            "^/work/input/([0-9]{1,3})/[A-Za-z_$][A-Za-z0-9_$-]*\\.java:([1-9][0-9]{0,8}): error: (.+)$");
    private final String image;
    public record Result(String status, List<Finding> findings) {}

    public SpotBugsAnalyzer(@Value("${app.spotbugs-image:}") String image) {
        this.image = image.strip();
    }

    public boolean configured() {
        return !image.isEmpty();
    }

    public Result analyze(List<Source> sources) {
        if (!configured()) return outcome("NOT_CONFIGURED");
        if (!image.matches("[a-z0-9][a-z0-9._/:-]*")) return outcome("FAILED");
        String container = "codelens-spotbugs-" + UUID.randomUUID();
        Path scratch = null;
        Process process = null;
        try {
            scratch = Files.createTempDirectory("codelens-spotbugs-");
            Path input = scratch.resolve("sources.zip");
            Path output = scratch.resolve("report.xml");
            var paths = new HashMap<String, String>();
            try (var archive = new ZipOutputStream(Files.newOutputStream(input))) {
                for (int i = 0; i < sources.size(); i++) {
                    Source source = sources.get(i);
                    String name = source.path().substring(source.path().lastIndexOf('/') + 1);
                    if (!name.matches("[A-Za-z_$][A-Za-z0-9_$-]*\\.java")) return outcome("UNSUPPORTED_FILENAME");
                    archive.putNextEntry(new ZipEntry(i + "/" + name));
                    archive.write(source.code().getBytes(StandardCharsets.UTF_8));
                    archive.closeEntry();
                    paths.merge(name, source.path(), (first, second) -> "");
                }
            }
            process = new ProcessBuilder("docker", "run", "-i", "--rm", "--pull=never", "--name", container,
                    "--network=none", "--read-only", "--cap-drop=ALL", "--security-opt=no-new-privileges:true",
                    "--memory=512m", "--memory-swap=512m", "--cpus=1", "--pids-limit=64",
                    "--tmpfs", "/work:rw,nosuid,nodev,noexec,size=64m,mode=1777",
                    "--tmpfs", "/tmp:rw,nosuid,nodev,noexec,size=16m,mode=1777",
                    image).redirectInput(input.toFile()).redirectOutput(output.toFile())
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!process.waitFor(45, TimeUnit.SECONDS)) return outcome("TIMED_OUT");
            if (process.exitValue() == 20) return new Result("COMPILATION_FAILED", compilerFindings(output, sources));
            if (process.exitValue() != 0) return outcome("FAILED");
            return new Result("COMPLETE", readReport(output, paths));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return outcome("FAILED");
        } catch (Exception failure) {
            return outcome("FAILED");
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                stop(container);
            }
            if (scratch != null) clean(scratch);
        }
    }

    private static List<Finding> compilerFindings(Path output, List<Source> sources) throws IOException {
        try (var stream = Files.newInputStream(output)) {
            return new String(stream.readNBytes(32768), StandardCharsets.UTF_8).lines().flatMap(line -> {
                var match = COMPILER_ERROR.matcher(line);
                if (!match.matches()) return java.util.stream.Stream.empty();
                int file = Integer.parseInt(match.group(1));
                if (file >= sources.size()) return java.util.stream.Stream.empty();
                return java.util.stream.Stream.of(new Finding("ERROR", "Compilation error", match.group(3),
                        "Fix the compiler error and submit again. The worker supports Java 21 and standard JDK libraries.",
                        sources.get(file).path(), Integer.parseInt(match.group(2)), "Java compiler"));
            }).limit(20).toList();
        }
    }

    private static List<Finding> readReport(Path output, Map<String, String> paths) throws Exception {
        var xml = DocumentBuilderFactory.newInstance();
        xml.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        xml.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        xml.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        var entries = xml.newDocumentBuilder().parse(output.toFile()).getElementsByTagName("BugInstance");
        var findings = new ArrayList<Finding>();
        for (int i = 0; i < entries.getLength() && findings.size() < 1000; i++) {
            var entry = (Element) entries.item(i);
            var locations = entry.getElementsByTagName("SourceLine");
            Element best = null;
            for (int j = 0; j < locations.getLength(); j++) {
                var location = (Element) locations.item(j);
                String file = paths.get(location.getAttribute("sourcefile"));
                if (file == null || file.isEmpty()) continue;
                if (best == null) best = location;
                if ("true".equals(location.getAttribute("primary"))) {
                    best = location;
                    break;
                }
            }
            if (best != null) {
                String start = best.getAttribute("start");
                Integer line = start.matches("[1-9][0-9]{0,8}") ? Integer.valueOf(start) : null;
                String rule = entry.getAttribute("type");
                var messages = entry.getElementsByTagName("LongMessage");
                String message = messages.getLength() == 0 ? rule : messages.item(0).getTextContent();
                findings.add(new Finding("1".equals(entry.getAttribute("priority")) ? "ERROR" : "WARNING",
                        rule, message, "Review the behavior described by the SpotBugs diagnostic.",
                        paths.get(best.getAttribute("sourcefile")), line, "SpotBugs"));
            }
        }
        return List.copyOf(findings);
    }

    private static Result outcome(String status) { return new Result(status, List.of()); }

    private static void stop(String container) {
        try {
            var cleanup = new ProcessBuilder("docker", "rm", "-f", container)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!cleanup.waitFor(5, TimeUnit.SECONDS)) cleanup.destroyForcibly();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException ignored) {
            // The container runtime is unavailable.
        }
    }

    private static void clean(Path scratch) {
        try (var paths = Files.walk(scratch)) {
            for (Path file : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // Container cleanup may still be releasing its bind mount.
        }
    }
}
