package com.codereview.backend.controller;

import com.codereview.backend.dto.ReviewData.*;
import com.codereview.backend.service.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/reviews")
@org.springframework.context.annotation.Profile("!bootstrap")
public class ReviewController {
    private final SourceReader sources;
    private final ReviewService reviews;
    private final GithubRepositorySource github;
    private final ReviewNotifications notifications;

    public ReviewController(SourceReader sources, ReviewService reviews, GithubRepositorySource github,
                     ReviewNotifications notifications) {
        this.sources = sources;
        this.reviews = reviews;
        this.github = github;
        this.notifications = notifications;
    }

    @PostMapping("/github")
    @ResponseStatus(HttpStatus.CREATED)
    public Detail github(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Github request) {
        return reviews.submit(AuthService.userId(jwt), request.projectName(), github.download(request.repository()),
                Boolean.TRUE.equals(request.aiReview()), GithubRepositorySource.slug(request.repository()));
    }

    @PostMapping("/compare")
    @ResponseStatus(HttpStatus.CREATED)
    public Comparison compare(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CompareCode request) {
        return reviews.compare(AuthService.userId(jwt), request.projectName(),
                sources.paste(request.fileName(), request.before()), sources.paste(request.fileName(), request.after()));
    }

    @PostMapping("/paste")
    @ResponseStatus(HttpStatus.CREATED)
    public Detail paste(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Paste data) {
        return reviews.submit(AuthService.userId(jwt), data.projectName(), sources.paste(data.fileName(), data.code()),
                Boolean.TRUE.equals(data.aiReview()));
    }

    @PostMapping(consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public Detail upload(@AuthenticationPrincipal Jwt jwt, @RequestParam @NotBlank @Size(max = 120) String projectName,
                  @RequestParam List<MultipartFile> files, @RequestParam(defaultValue = "false") boolean aiReview) {
        return reviews.submit(AuthService.userId(jwt), projectName, sources.files(files), aiReview);
    }

    @GetMapping("/analyzers")
    public AnalyzerConfiguration analyzers() {
        return reviews.analyzerConfiguration();
    }

    @GetMapping
    public List<Summary> recent(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") @Size(max = 120) String q,
                         @RequestParam(defaultValue = "") @Pattern(regexp = "|PASTE|FILES|ZIP|GITHUB") String type,
                         @RequestParam(defaultValue = "0") @Min(0) int page) {
        return reviews.recent(AuthService.userId(jwt), q, type, page);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        reviews.delete(AuthService.userId(jwt), id);
    }

    @GetMapping("/{id}")
    public Detail detail(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return reviews.detail(AuthService.userId(jwt), id);
    }

    @PostMapping("/{id}/email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void email(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        notifications.send(AuthService.userId(jwt), id);
    }
}
