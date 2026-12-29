package com.codereview.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GithubRepositorySourceTests {
    @Test
    void normalizesOwnerAndRepositoryToGithubArchiveEndpoint() {
        var expected = "https://api.github.com/repos/owner/code.example/zipball";
        assertThat(GithubRepositorySource.archiveEndpoint("owner/code.example").toString()).isEqualTo(expected);
        assertThat(GithubRepositorySource.archiveEndpoint("https://github.com/owner/code.example.git/").toString())
                .isEqualTo(expected);
    }

    @Test
    void rejectsUnrelatedHostsAndUnexpectedPaths() {
        for (String repository : new String[]{"https://example.test/owner/repo", "owner/../repo", "owner/repo?ref=main",
                "https://github.com/owner/repo/tree/main", "owner/.."}) {
            assertThatThrownBy(() -> GithubRepositorySource.archiveEndpoint(repository))
                    .isInstanceOf(ResponseStatusException.class).hasMessageContaining("public GitHub repository");
        }
    }

    @Test
    void acceptsOnlyHttpsGithubArchiveRedirects() {
        assertThat(GithubRepositorySource.archiveRedirect("https://codeload.github.com/owner/repo/legacy.zip/main")
                .getHost()).isEqualTo("codeload.github.com");
        for (String location : new String[]{"http://codeload.github.com/file", "https://codeload.github.com.example.test/file",
                "https://codeload.github.com@127.0.0.1/file", "https://codeload.github.com:443/file"}) {
            assertThatThrownBy(() -> GithubRepositorySource.archiveRedirect(location))
                    .isInstanceOf(ResponseStatusException.class).hasMessageContaining("repository archive");
        }
    }
}
