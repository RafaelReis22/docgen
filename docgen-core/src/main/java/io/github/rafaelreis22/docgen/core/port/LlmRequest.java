package io.github.rafaelreis22.docgen.core.port;

import java.util.Objects;

/**
 * @param system the Instruction Set (trusted, written by us)
 * @param user   the Contextual Prompt (contains untrusted project content, already redacted)
 */
public record LlmRequest(String system, String user) {

    public LlmRequest {
        Objects.requireNonNull(system, "system");
        Objects.requireNonNull(user, "user");
    }
}
