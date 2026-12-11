package com.mb.livedataservice.api.controller;

import com.mb.livedataservice.service.WikipediaService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/// Reference:
///
/// [Stream Source: Streaming in Java with Virtual Threads](<a href="https://www.youtube.com/watch?v=UVYkfc7t04E">...</a>)
///
/// [stream-source](https://github.com/spring-projects-experimental/stream-source)
@RestController
@RequiredArgsConstructor
class WikipediaController {

    private final WikipediaService wikipediaService;

    /**
     * Streams one wiki's edits to the browser as Server-Sent Events.
     */
    @GetMapping(path = "/edits", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    void edits(@RequestParam(defaultValue = "enwiki") String wiki, HttpServletResponse response) throws Exception {
        response.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
        wikipediaService.stream(wiki, response.getOutputStream());
    }
}
