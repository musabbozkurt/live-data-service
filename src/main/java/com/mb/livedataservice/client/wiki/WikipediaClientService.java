package com.mb.livedataservice.client.wiki;

import com.mb.livedataservice.client.wiki.response.WikipediaEdit;
import io.spring.streamsource.Sink;
import io.spring.streamsource.Source;
import io.spring.streamsource.task.SourceTask;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Opens the public Wikimedia recent changes stream: every edit on every wiki, live.
 * No API key needed. See <a href="https://wikitech.wikimedia.org/wiki/Event_Platform/EventStreams_HTTP_Service">...</a>
 */
@Service
public class WikipediaClientService {

    private final WikipediaClient wikipediaClient;
    private final JsonMapper jsonMapper;

    WikipediaClientService(WikipediaClient wikipediaClient, JsonMapper jsonMapper) {
        this.wikipediaClient = wikipediaClient;
        this.jsonMapper = jsonMapper;
    }

    public Source<WikipediaEdit> edits() {
        return SourceTask.fromProducer((Sink<WikipediaEdit> sink) -> {
            var body = wikipediaClient.recentChanges();

            Objects.requireNonNull(body, "Wikipedia sent an empty response");

            try (var reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    // The stream sends blank keep-alive lines between edits
                    if (!line.isBlank()) {
                        sink.send(WikipediaEdit.from(jsonMapper.readTree(line)));
                    }
                }
            }

        }).start();
    }
}
