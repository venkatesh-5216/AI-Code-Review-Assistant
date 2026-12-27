package com.codereview.backend.controller;

import com.codereview.backend.dto.AuthRequests.*;
import com.codereview.backend.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@org.springframework.context.annotation.Profile("!bootstrap")
class AuthController {
    private final AuthService auth;

    AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    Profile register(@Valid @RequestBody Register request) { return auth.register(request); }

    @PostMapping("/login")
    Session login(@Valid @RequestBody Login request) { return auth.login(request); }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal Jwt jwt) { auth.logout(jwt); }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void forgot(@Valid @RequestBody Forgot request) { auth.forgot(request); }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset(@Valid @RequestBody Reset request) { auth.reset(request); }

    @GetMapping("/profile")
    Profile profile(@AuthenticationPrincipal Jwt jwt) { return auth.profile(jwt); }

    @PatchMapping("/profile")
    Profile profile(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ProfileUpdate request) {
        return auth.update(jwt, request);
    }
}
