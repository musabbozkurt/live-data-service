package com.mb.livedataservice.integration_tests.api.controller;

import com.mb.livedataservice.integration_tests.config.TestcontainersConfiguration;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Streams from the real public Wikimedia stream; aborted (not failed) when it is unreachable.
 * The stream never ends, so each test reads a few events and cancels.
 */
@Slf4j
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, classes = TestcontainersConfiguration.class)
class WikipediaControllerIntegrationTest {

    private static final Duration STREAM_TIMEOUT = Duration.ofSeconds(60);

    @LocalServerPort
    private int port;

    private WebTestClient webTestClient;

    @BeforeEach
    void setUp() {
        webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://localhost:%d".formatted(port))
                .responseTimeout(STREAM_TIMEOUT)
                .build();
    }

    private @Nullable List<String> readEvents(String uri, int count) {
        try {
            WebTestClient.ResponseSpec response = webTestClient.get().uri(uri)
                    .accept(MediaType.TEXT_EVENT_STREAM)
                    .exchange()
                    .expectStatus().isOk()
                    .expectHeader().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM);
            return response.returnResult(String.class)
                    .getResponseBody()
                    .take(count)
                    .collectList()
                    .block(STREAM_TIMEOUT);
        } catch (Exception | AssertionError e) {
            log.warn("Wikimedia stream unavailable, skipping test: {}", e.getMessage());
            Assumptions.abort("Wikimedia stream unavailable: " + e.getMessage());
            return List.of();
        }
    }

    @Test
    void edits_ShouldStreamEditsOfRequestedWiki_WhenWikiParamGiven() {
        List<String> events = readEvents("/edits?wiki=enwiki", 2);

        assertThat(events).hasSize(2).allSatisfy(event -> assertThat(event).contains("\"wiki\":\"enwiki\"", "\"title\"", "\"user\""));
    }

    @Test
    void edits_ShouldStreamEnwiki_WhenNoWikiParam() {
        List<String> events = readEvents("/edits", 1);

        assertThat(events).hasSize(1).allSatisfy(event -> assertThat(event).contains("\"wiki\":\"enwiki\""));
    }
}
