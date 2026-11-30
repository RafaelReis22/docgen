package io.github.rafaelreis22.docgen.core.application.ai;

import io.github.rafaelreis22.docgen.core.TestModels;
import io.github.rafaelreis22.docgen.core.domain.DocumentationTexts;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;
import io.github.rafaelreis22.docgen.core.port.LlmRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DescriptionEnricherTest {

    private final ProjectModel model = TestModels.shop();
    private final PromptAssembler assembler = new PromptAssembler("English", new SecretRedactor());

    /** Answers each prompt type with valid JSON. */
    private static String validAnswer(LlmRequest request) {
        if (request.user().contains("architectural overview")) {
            return "{\"overview\": \"AI overview.\"}";
        }
        if (request.user().contains("HTTP endpoint")) {
            return "{\"summary\": \"AI summary\", \"description\": \"AI description.\"}";
        }
        return "{\"description\": \"AI component.\"}";
    }

    @Test
    void deterministicOnlyNeverNeedsAModel() {
        DescriptionEnricher.Result result = DescriptionEnricher.deterministicOnly().enrich(model, List.of());

        assertFalse(result.stats().aiEnabled());
        assertEquals("Creates an item.", result.texts().endpoints().get("POST /items").summary());
        assertEquals("Get", result.texts().endpoints().get("GET /items/{id}").summary());
        assertTrue(result.texts().architectureOverview().startsWith("shop is organised in layers"));
    }

    @Test
    void replacesProseWithAiAnswersWithinBudget() {
        FakeLlm llm = new FakeLlm(DescriptionEnricherTest::validAnswer);

        DescriptionEnricher.Result result = new DescriptionEnricher(llm, assembler, 100).enrich(model, List.of());
        DocumentationTexts texts = result.texts();

        assertEquals("AI overview.", texts.architectureOverview());
        assertEquals("AI summary", texts.endpoints().get("POST /items").summary());
        assertEquals("AI component.", texts.components().get("shop.ItemService"));
        // 1 architecture + 4 endpoints + 6 components (controller, service, repository, 2 DTOs, enum) = 11
        assertEquals(11, result.stats().paidCalls());
        assertEquals(11, llm.requests.size());
    }

    @Test
    void respectsTheBudgetAndServesCachedAnswersBeyondIt() {
        FakeLlm llm = new FakeLlm(DescriptionEnricherTest::validAnswer);
        LlmRequest cachedEndpoint = assembler.endpointPrompt(model, model.endpoints().get(3), List.of());
        llm.cache.put(cachedEndpoint.user(), "{\"summary\": \"From cache\"}");

        DescriptionEnricher.Result result = new DescriptionEnricher(llm, assembler, 2).enrich(model, List.of());

        assertEquals(2, llm.requests.size(), "no paid call beyond the budget");
        assertEquals(2, result.stats().paidCalls());
        assertEquals(1, result.stats().cacheHits());
        assertEquals(8, result.stats().skippedByBudget());
        assertEquals("From cache", result.texts().endpoints().get("DELETE /items/{id}/{version}").summary());
        assertEquals("Get", result.texts().endpoints().get("GET /items/{id}").summary(), "beyond budget: deterministic");
    }

    @Test
    void fallsBackToDeterministicTextWhenAnswersAreInvalid() {
        FakeLlm llm = new FakeLlm(r -> "Sorry, I can't produce JSON today.");

        DescriptionEnricher.Result result = new DescriptionEnricher(llm, assembler, 100).enrich(model, List.of());

        assertEquals(11, result.stats().rejected());
        assertEquals("Creates an item.", result.texts().endpoints().get("POST /items").summary());
        assertTrue(result.texts().components().isEmpty());
    }

    @Test
    void discardsRejectedAnswersSoTheNextRunRetriesThem() {
        FakeLlm llm = new FakeLlm(r -> r.user().contains("HTTP endpoint") ? "not json" : validAnswer(r));

        new DescriptionEnricher(llm, assembler, 100).enrich(model, List.of());

        assertEquals(model.endpoints().size(), llm.discarded.size(), "every rejected endpoint answer is discarded");
        assertTrue(llm.discarded.stream().allMatch(r -> r.user().contains("HTTP endpoint")),
                "valid answers must stay cached");
    }

    @Test
    void keepsDeterministicFieldsTheModelLeftOut() {
        FakeLlm llm = new FakeLlm(r -> "{\"description\": \"Only a description.\"}");

        DocumentationTexts texts = new DescriptionEnricher(llm, assembler, 100).enrich(model, List.of()).texts();

        assertEquals("Creates an item.", texts.endpoints().get("POST /items").summary());
        assertEquals("Only a description.", texts.endpoints().get("POST /items").description());
    }

    @Test
    void stopsCallingAfterRepeatedFailures() {
        FakeLlm llm = FakeLlm.failing();

        DescriptionEnricher.Result result = new DescriptionEnricher(llm, assembler, 100).enrich(model, List.of());

        assertEquals(DescriptionEnricher.MAX_CONSECUTIVE_FAILURES, llm.requests.size());
        assertTrue(result.stats().aborted());
        assertEquals("HTTP 401: invalid key", result.stats().lastError());
        assertEquals("Creates an item.", result.texts().endpoints().get("POST /items").summary());
    }

    @Test
    void aiCannotChangeTheSetOfDocumentedEndpoints() {
        FakeLlm llm = new FakeLlm(r -> "{\"summary\": \"x\", \"description\": \"y\", \"endpoints\": [\"GET /admin\"]}");

        DocumentationTexts texts = new DescriptionEnricher(llm, assembler, 100).enrich(model, List.of()).texts();

        assertEquals(model.endpoints().stream().map(e -> e.id()).sorted().toList(),
                texts.endpoints().keySet().stream().sorted().toList());
    }
}
