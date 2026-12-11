package com.mb.livedataservice.integration_tests.client;

import com.mb.livedataservice.client.wiki.WikipediaClientService;
import com.mb.livedataservice.client.wiki.response.WikipediaEdit;
import com.mb.livedataservice.integration_tests.config.TestcontainersConfiguration;
import io.spring.streamsource.Source;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Calls the real public Wikimedia recent changes stream; aborted (not failed) when it is unreachable.
 */
@Slf4j
@SpringBootTest(classes = TestcontainersConfiguration.class)
class WikipediaClientServiceIntegrationTest {

    private static final int EDITS_TO_READ = 3;

    @Autowired
    private WikipediaClientService wikipediaClientService;

    @Test
    void edits_ShouldEmitParsedEdits_WhenConnectedToWikimediaStream() {
        List<WikipediaEdit> received = new ArrayList<>();
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
                try (Source<WikipediaEdit> edits = wikipediaClientService.edits()) {
                    while (received.size() < EDITS_TO_READ && edits.receiveNext()) {
                        received.add(edits.next());
                    }
                }
            });
        } catch (Exception | AssertionError e) {
            log.warn("Wikimedia stream unavailable, skipping test: {}", e.getMessage());
            Assumptions.abort("Wikimedia stream unavailable: " + e.getMessage());
        }

        assertThat(received).hasSize(EDITS_TO_READ).allSatisfy(edit -> {
            assertThat(edit.wiki()).isNotBlank();
            assertThat(edit.title()).isNotBlank();
            assertThat(edit.type()).isNotBlank();
        });
    }
}
