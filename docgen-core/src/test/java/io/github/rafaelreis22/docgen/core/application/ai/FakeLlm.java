package io.github.rafaelreis22.docgen.core.application.ai;

import io.github.rafaelreis22.docgen.core.port.LlmException;
import io.github.rafaelreis22.docgen.core.port.LlmPort;
import io.github.rafaelreis22.docgen.core.port.LlmRequest;
import io.github.rafaelreis22.docgen.core.port.LlmResponse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** Scriptable LLM double; records every request it receives. */
final class FakeLlm implements LlmPort {

    final List<LlmRequest> requests = new ArrayList<>();
    final Map<String, String> cache = new HashMap<>();
    private final Function<LlmRequest, String> answer;

    FakeLlm(Function<LlmRequest, String> answer) {
        this.answer = answer;
    }

    static FakeLlm failing() {
        return new FakeLlm(r -> {
            throw new LlmException("HTTP 401: invalid key");
        });
    }

    @Override
    public LlmResponse complete(LlmRequest request) {
        requests.add(request);
        return new LlmResponse(answer.apply(request), false);
    }

    @Override
    public Optional<LlmResponse> cached(LlmRequest request) {
        return Optional.ofNullable(cache.get(request.user())).map(text -> new LlmResponse(text, true));
    }

    final List<LlmRequest> discarded = new ArrayList<>();

    @Override
    public void discard(LlmRequest request) {
        discarded.add(request);
        cache.remove(request.user());
    }

    @Override
    public String modelId() {
        return "fake/model";
    }
}
