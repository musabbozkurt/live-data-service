package com.mb.livedataservice.config;

import com.mb.livedataservice.client.jsonplaceholder.TodoService;
import com.mb.livedataservice.client.wiki.WikipediaClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.support.RestClientHttpServiceGroupConfigurer;
import org.springframework.web.service.registry.ImportHttpServices;

@Configuration
@ImportHttpServices(group = "wikipedia", types = {WikipediaClient.class})
@ImportHttpServices(group = "jsonplaceholder", types = {TodoService.class})
public class SpringBoot4RestClientConfig {

    @Bean
    RestClientHttpServiceGroupConfigurer groupConfigurer() {
        return groups -> {
            groups.filterByName("jsonplaceholder")
                    .forEachClient((_, b) -> b.baseUrl("https://jsonplaceholder.typicode.com/"));

            groups.filterByName("wikipedia")
                    .forEachClient((_, b) -> b
                            .baseUrl("https://stream.wikimedia.org/v2/stream")
                            // Closing the stream must hang up on the endless response; Apache's client would drain it instead
                            .requestFactory(new JdkClientHttpRequestFactory())
                            .defaultHeader("User-Agent", "stream-source-live-edits-demo/0.1")
                            .defaultHeader("Accept", "application/json"));
        };
    }

    /**
     * Example configuration for multiple HTTP service groups.
     * <p>
     * To configure multiple groups, use the {@code @ImportHttpServices} annotation
     * multiple times with different group names:
     * </p>
     * <pre>
     * &#64;ImportHttpServices(group = "GitHub", types = {GithubService.class})
     * &#64;ImportHttpServices(group = "jsonplaceholder", types = {TodoService.class, PostService.class})
     * </pre>
     *
     * @see ImportHttpServices
     */
    @Bean
    RestClientHttpServiceGroupConfigurer multipleGroupConfigurer() {
        return groups -> groups.filterByName("github")
                .forEachClient((_, b) -> b
                        .baseUrl("https://api.github.com")
                        .defaultHeader("Accept", "application/vnd.github.v3+json")
                        .build()
                );
    }
}
