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
class ReviewController {
    private final SourceReader sources;
    private final ReviewService reviews;

    ReviewController(SourceReader sources, ReviewService reviews) {
        this.sources = sources;
        this.reviews = reviews;
    }

    @PostMapping("/paste")
    @ResponseStatus(HttpStatus.CREATED)
    Detail paste(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Paste data) {
        return reviews.submit(AuthService.userId(jwt), data.projectName(), sources.paste(data.fileName(), data.code()),
                Boolean.TRUE.equals(data.aiReview()));
    }

    @PostMapping(consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    Detail upload(@AuthenticationPrincipal Jwt jwt, @RequestParam @NotBlank @Size(max = 120) String projectName,
                  @RequestParam List<MultipartFile> files, @RequestParam(defaultValue = "false") boolean aiReview) {
        return reviews.submit(AuthService.userId(jwt), projectName, sources.files(files), aiReview);
    }

    @GetMapping
    List<Summary> recent(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") @Size(max = 120) String q,
                         @RequestParam(defaultValue = "") @Pattern(regexp = "|PASTE|FILES|ZIP") String type,
                         @RequestParam(defaultValue = "0") @Min(0) int page) {
        return reviews.recent(AuthService.userId(jwt), q, type, page);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        reviews.delete(AuthService.userId(jwt), id);
    }

    @GetMapping("/{id}")
    Detail detail(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return reviews.detail(AuthService.userId(jwt), id);
    }
}
