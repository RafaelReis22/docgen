package io.github.rafaelreis22.docgen.infra.llm;

import io.github.rafaelreis22.docgen.core.port.LlmPort;
import io.github.rafaelreis22.docgen.core.port.LlmRequest;
import io.github.rafaelreis22.docgen.core.port.LlmResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CachingLlmClientTest {

    @TempDir
    Path tmp;

    /** Counts calls and answers with a numbered text. */
    private static final class CountingLlm implements LlmPort {
        final List<LlmRequest> calls = new ArrayList<>();
        private final String model;

        CountingLlm(String model) {
            this.model = model;
        }

        @Override
        public LlmResponse complete(LlmRequest request) {
            calls.add(request);
            return new LlmResponse("answer-" + calls.size(), false);
        }

        @Override
        public String modelId() {
            return model;
        }
    }

    private final LlmRequest request = new LlmRequest("sys", "user");

    private Path cacheFile() {
        return tmp.resolve("cache/llm-cache.json");
    }

    @Test
    void servesRepeatedPromptsFromTheCache() {
        CountingLlm delegate = new CountingLlm("m1");
        CachingLlmClient cache = new CachingLlmClient(delegate, cacheFile());

        LlmResponse first = cache.complete(request);
        LlmResponse second = cache.complete(request);

        assertFalse(first.fromCache());
        assertTrue(second.fromCache());
        assertEquals(first.text(), second.text());
        assertEquals(1, delegate.calls.size());
    }

    @Test
    void persistsAnswersAcrossRuns() {
        new CachingLlmClient(new CountingLlm("m1"), cacheFile()).complete(request);

        CountingLlm nextRun = new CountingLlm("m1");
        CachingLlmClient cache = new CachingLlmClient(nextRun, cacheFile());

        assertEquals("answer-1", cache.cached(request).orElseThrow().text());
        assertTrue(nextRun.calls.isEmpty());
    }

    @Test
    void changingTheModelInvalidatesCachedAnswers() {
        new CachingLlmClient(new CountingLlm("m1"), cacheFile()).complete(request);

        CachingLlmClient otherModel = new CachingLlmClient(new CountingLlm("m2"), cacheFile());

        assertTrue(otherModel.cached(request).isEmpty());
    }

    @Test
    void storesHashesNotPrompts() throws IOException {
        new CachingLlmClient(new CountingLlm("m1"), cacheFile())
                .complete(new LlmRequest("sys", "confidential project context"));

        assertFalse(Files.readString(cacheFile()).contains("confidential project context"));
    }

    @Test
    void discardedAnswersAreForgottenAndRefetched() {
        CountingLlm delegate = new CountingLlm("m1");
        CachingLlmClient cache = new CachingLlmClient(delegate, cacheFile());
        cache.complete(request);

        cache.discard(request);

        assertTrue(cache.cached(request).isEmpty());
        assertTrue(new CachingLlmClient(new CountingLlm("m1"), cacheFile()).cached(request).isEmpty(),
                "the discard must be persisted, not only kept in memory");
        assertEquals("answer-2", cache.complete(request).text());
    }

    @Test
    void ignoresACorruptCacheFile() throws IOException {
        Files.createDirectories(cacheFile().getParent());
        Files.writeString(cacheFile(), "{not json");

        CountingLlm delegate = new CountingLlm("m1");
        CachingLlmClient cache = new CachingLlmClient(delegate, cacheFile());

        assertEquals("answer-1", cache.complete(request).text());
        assertEquals(1, cache.size());
    }
}
