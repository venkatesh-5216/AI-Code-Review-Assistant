package com.codereview.backend.service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class GithubRepositorySource {
    private static final Pattern REPOSITORY = Pattern.compile(
            "(?:https://github\\.com/)?([A-Za-z0-9](?:[A-Za-z0-9-]{0,38}))/([A-Za-z0-9_.-]{1,100})/?",
            Pattern.CASE_INSENSITIVE);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Semaphore downloads = new Semaphore(2);
    private final SourceReader sources;

    public GithubRepositorySource(SourceReader sources) {
        this.sources = sources;
    }

    public SourceReader.Submission download(String repository) {
        URI archiveEndpoint = archiveEndpoint(repository);
        if (!downloads.tryAcquire()) {
            throw problem(HttpStatus.SERVICE_UNAVAILABLE, "GitHub imports are busy. Try again shortly.");
        }
        try {
            var response = http.send(request(archiveEndpoint).header("Accept", "application/vnd.github+json").build(),
                    HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() == 404) {
                throw problem(HttpStatus.NOT_FOUND, "Public GitHub repository not found. Check its name or upload a ZIP.");
            }
            if (response.statusCode() == 403 || response.statusCode() == 429) {
                throw problem(HttpStatus.SERVICE_UNAVAILABLE, "GitHub has limited repository imports. Try later or upload a ZIP.");
            }
            if (response.statusCode() != 302) throw unavailable();
            URI download = archiveRedirect(response.headers().firstValue("location").orElse(""));
            var archive = http.send(request(download).build(), HttpResponse.BodyHandlers.ofInputStream());
            try (var input = archive.body()) {
                if (archive.statusCode() != 200) throw unavailable();
                if (archive.headers().firstValueAsLong("content-length").orElse(0) > SourceReader.TOTAL_LIMIT) {
                    throw tooLarge();
                }
                return sources.github(readArchive(input));
            }
        } catch (IOException | TimeoutException | ExecutionException error) {
            throw unavailable();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } finally {
            downloads.release();
        }
    }

    static URI archiveEndpoint(String repository) {
        return URI.create("https://api.github.com/repos/" + slug(repository) + "/zipball");
    }

    public static String slug(String repository) {
        var matcher = REPOSITORY.matcher(repository.strip());
        if (!matcher.matches()) throw invalidRepository();
        String name = matcher.group(2).replaceFirst("(?i)\\.git$", "");
        if (name.isEmpty() || name.equals(".") || name.equals("..")) throw invalidRepository();
        return (matcher.group(1) + "/" + name).toLowerCase(java.util.Locale.ROOT);
    }

    static URI archiveRedirect(String location) {
        URI uri;
        try {
            uri = URI.create(location);
        } catch (IllegalArgumentException error) {
            throw unavailable();
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || !"codeload.github.com".equalsIgnoreCase(uri.getHost())
                || uri.getUserInfo() != null || uri.getPort() != -1 || uri.getFragment() != null) {
            throw unavailable();
        }
        return uri;
    }

    private static byte[] readArchive(InputStream input)
            throws InterruptedException, ExecutionException, TimeoutException {
        var transfer = new FutureTask<>(() -> input.readNBytes(SourceReader.TOTAL_LIMIT + 1));
        Thread.startVirtualThread(transfer);
        try {
            byte[] data = transfer.get(20, TimeUnit.SECONDS);
            if (data.length > SourceReader.TOTAL_LIMIT) throw tooLarge();
            return data;
        } finally {
            transfer.cancel(true);
        }
    }

    private static HttpRequest.Builder request(URI uri) {
        return HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15)).header("User-Agent", "CodeLens-AI");
    }

    private static ResponseStatusException invalidRepository() {
        return problem(HttpStatus.BAD_REQUEST, "Enter a public GitHub repository as owner/repo or its GitHub URL.");
    }

    private static ResponseStatusException tooLarge() {
        return problem(HttpStatus.BAD_REQUEST, "GitHub archive exceeds 8 MiB. Upload a smaller ZIP.");
    }

    private static ResponseStatusException unavailable() {
        return problem(HttpStatus.BAD_GATEWAY, "GitHub did not provide a repository archive. Try again or upload a ZIP.");
    }

    private static ResponseStatusException problem(HttpStatus status, String detail) {
        return new ResponseStatusException(status, detail);
    }
}
