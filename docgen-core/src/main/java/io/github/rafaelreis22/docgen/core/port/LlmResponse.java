package io.github.rafaelreis22.docgen.core.port;

import java.util.Objects;

/** @param fromCache true when served by a cache instead of a paid model call */
public record LlmResponse(String text, boolean fromCache) {

    public LlmResponse {
        Objects.requireNonNull(text, "text");
    }
}
