package com.codereview.backend.dto;

import jakarta.validation.constraints.*;

public final class AuthRequests {
    private AuthRequests() {}

    public record Register(@NotBlank @Size(max = 100) String name,
                           @NotBlank @Email @Size(max = 254) String email,
                           @NotBlank @Size(min = 12, max = 72) String password,
                           @Size(max = 72) String confirmPassword) {}
    public record Login(@NotBlank @Email @Size(max = 254) String email,
                        @NotBlank @Size(max = 72) String password) {}
    public record Forgot(@NotBlank @Email @Size(max = 254) String email) {}
    public record Reset(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token,
                        @NotBlank @Size(min = 12, max = 72) String password,
                        @Size(max = 72) String confirmPassword) {}
    public record ProfileUpdate(@NotBlank @Size(max = 100) String name) {}
    public record Profile(long id, String name, String email) {}
    public record Session(String accessToken, Profile user) {}
}
