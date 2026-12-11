package com.mb.livedataservice.service;

import com.mb.livedataservice.client.wiki.WikipediaClientService;
import com.mb.livedataservice.client.wiki.response.WikipediaEdit;
import io.spring.streamsource.Source;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

@Slf4j
@Service
@RequiredArgsConstructor
public class WikipediaService {

    private final WikipediaClientService wikipediaClientService;
    private final JsonMapper jsonMapper;

    /**
     * Writes one wiki's edits to the stream as Server-Sent Events.
     *
     * <p>A plain blocking loop on the calling thread. With virtual threads on,
     * that thread is cheap, so holding it open for minutes costs almost nothing.
     * When the browser leaves, the next write fails, the try block exits, and the
     * Source closes the connection to Wikipedia.
     */
    public void stream(String wiki, OutputStream out) throws Exception {
        log.info("Streaming {} on {}", wiki, Thread.currentThread());
        try (Source<WikipediaEdit> edits = wikipediaClientService.edits()) {   // closing the Source hangs up on Wikipedia
            while (edits.receiveNext()) {                                      // blocks until Wikipedia sends the next change
                WikipediaEdit edit = edits.next();
                if (edit.wiki().equals(wiki)) {
                    send(out, edit);                                           // throws when the browser has gone away
                }
            }
        }
    }

    private void send(OutputStream out, WikipediaEdit edit) throws IOException {
        out.write(("data: " + jsonMapper.writeValueAsString(edit) + "\n\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}
