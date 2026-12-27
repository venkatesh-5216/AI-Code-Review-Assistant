package com.codereview.backend.analyzer;

import com.codereview.backend.service.SourceReader.Source;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AiReviewerTests {
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = mock(HttpClient.class);
    private final AiReviewer reviewer = new AiReviewer(json, "test-key", "test-model", http);
    private final List<Source> sources = List.of(new Source("src/Example.java", "class Example {}"));

    @Test
    void skipsSendingCodeWithoutConsent() {
        assertThat(reviewer.analyze(sources, false).status()).isEqualTo("NOT_REQUESTED");
        verifyNoInteractions(http);
    }

    @Test
    void skipsSendingCodeWhenTheKeyIsMissing() {
        var unavailable = new AiReviewer(json, "", "test-model", http);
        assertThat(unavailable.analyze(sources, true).status()).isEqualTo("NOT_CONFIGURED");
        verifyNoInteractions(http);
    }

    @Test
    void providerTimeoutLeavesNoAiFindings() throws Exception {
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenThrow(new java.net.http.HttpTimeoutException("Test timeout"));

        var result = reviewer.analyze(sources, true);

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.findings()).isEmpty();
        assertThat(result.summary()).isNull();
    }

    @Test
    void acceptsStructuredReviewAndRejectsUnknownLocations() throws Exception {
        String content = """
                {"summary":"Review summary","documentation":"Class Example","findings":[
                  {"severity":"INFO","issue":"Naming","explanation":"Generic class name",
                   "suggestion":"Pick a descriptive name","fileName":"src/Example.java","lineNumber":1},
                  {"severity":"WARNING","issue":"Unknown source","explanation":"Invalid finding",
                   "suggestion":"Ignore","fileName":"Other.java","lineNumber":1}]}
                """;
        @SuppressWarnings("unchecked")
        HttpResponse<String> reply = mock(HttpResponse.class);
        when(reply.statusCode()).thenReturn(200);
        when(reply.body()).thenReturn(json.writeValueAsString(Map.of("choices", List.of(
                Map.of("finish_reason", "stop", "message", Map.of("content", content))))));
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(reply);

        var result = reviewer.analyze(sources, true);

        assertThat(result.status()).isEqualTo("COMPLETE");
        assertThat(result.documentation()).isEqualTo("Class Example");
        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.fileName()).isEqualTo("src/Example.java");
            assertThat(finding.analyzer()).isEqualTo("AI");
        });
    }
}
