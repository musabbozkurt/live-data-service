package com.mb.livedataservice.client.wiki;

import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.io.InputStream;

/**
 * Declarative client for the public Wikimedia recent changes stream.
 * Base URL and headers are set in SpringBoot4RestClientConfig.
 */
@HttpExchange
public interface WikipediaClient {

    @GetExchange("/recentchange")
    InputStream recentChanges();
}
