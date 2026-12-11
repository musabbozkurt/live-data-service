package com.mb.livedataservice.integration_tests.service;

import com.mb.livedataservice.integration_tests.config.TestcontainersConfiguration;
import com.mb.livedataservice.service.WikipediaService;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Streams from the real public Wikimedia stream; aborted (not failed) when it is unreachable.
 */
@Slf4j
@SpringBootTest(classes = TestcontainersConfiguration.class)
class WikipediaServiceIntegrationTest {

    private static final int EVENTS_TO_READ = 2;

    @Autowired
    private WikipediaService wikipediaService;

    @Test
    void stream_ShouldWriteSseEvents_WhenConnectedToWikimediaStream() {
        DisconnectingOutput out = new DisconnectingOutput();
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
                try {
                    wikipediaService.stream("enwiki", out);
                } catch (IOException e) {
                    assertThat(e).hasMessage("Client disconnected");
                }
            });
        } catch (Exception | AssertionError e) {
            log.warn("Wikimedia stream unavailable, skipping test: {}", e.getMessage());
            Assumptions.abort("Wikimedia stream unavailable: " + e.getMessage());
        }

        String body = out.toString(StandardCharsets.UTF_8);
        assertThat(body).startsWith("data: {").endsWith("}\n\n").contains("\"wiki\":\"enwiki\"");
        assertThat(body.split("\n\n")).hasSize(EVENTS_TO_READ);
    }

    /**
     * Plays the browser: collects events and "goes away" after the wanted number, which ends the stream.
     */
    private static class DisconnectingOutput extends ByteArrayOutputStream {
        private int events;

        @Override
        public synchronized void write(byte @NonNull [] b, int off, int len) {
            super.write(b, off, len);
        }

        @Override
        public void flush() throws IOException {
            if (++events >= EVENTS_TO_READ) {
                throw new IOException("Client disconnected");
            }
        }
    }
}
