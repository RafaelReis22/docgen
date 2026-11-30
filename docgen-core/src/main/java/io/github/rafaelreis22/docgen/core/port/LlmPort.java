package io.github.rafaelreis22.docgen.core.port;

import java.util.Optional;

/** Large Language Model boundary. Implementations must be safe to call sequentially. */
public interface LlmPort {

    /**
     * @throws LlmException when the model cannot produce an answer (network, auth, quota...)
     */
    LlmResponse complete(LlmRequest request);

    /**
     * Returns a previously stored answer without calling the model. Lets callers keep serving
     * cached text after the paid-call budget is exhausted. Default: no cache.
     */
    default Optional<LlmResponse> cached(LlmRequest request) {
        return Optional.empty();
    }

    /** Identifies provider + model; part of the cache key so switching models invalidates cached text. */
    String modelId();
}
