package com.mb.livedataservice.client.wiki.response;

import tools.jackson.databind.JsonNode;

public record WikipediaEdit(String wiki, String title, String user, boolean bot, String type, int sizeChange,
                            String url) {

    public static WikipediaEdit from(JsonNode event) {
        JsonNode length = event.path("length");
        return new WikipediaEdit(
                event.path("wiki").asString(""),
                event.path("title").asString(""),
                event.path("user").asString(""),
                event.path("bot").asBoolean(false),
                event.path("type").asString(""),
                length.path("new").asInt(0) - length.path("old").asInt(0),
                event.path("meta").path("uri").asString("")
        );
    }
}
