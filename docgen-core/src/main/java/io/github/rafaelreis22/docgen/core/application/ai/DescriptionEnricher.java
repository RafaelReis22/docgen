package io.github.rafaelreis22.docgen.core.application.ai;

import io.github.rafaelreis22.docgen.core.application.DeterministicTexts;
import io.github.rafaelreis22.docgen.core.application.ai.LlmResponseParser.Field;
import io.github.rafaelreis22.docgen.core.domain.BusinessRule;
import io.github.rafaelreis22.docgen.core.domain.CodeUnit;
import io.github.rafaelreis22.docgen.core.domain.DocumentationTexts;
import io.github.rafaelreis22.docgen.core.domain.DocumentationTexts.EndpointText;
import io.github.rafaelreis22.docgen.core.domain.Endpoint;
import io.github.rafaelreis22.docgen.core.domain.Layer;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;
import io.github.rafaelreis22.docgen.core.port.LlmException;
import io.github.rafaelreis22.docgen.core.port.LlmPort;
import io.github.rafaelreis22.docgen.core.port.LlmRequest;
import io.github.rafaelreis22.docgen.core.port.LlmResponse;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Produces {@link DocumentationTexts}. Starts from deterministic prose and lets the LLM replace it
 * element by element, within a call budget. Any failure degrades to the deterministic text.
 * Not thread-safe; one instance per run.
 */
public final class DescriptionEnricher {

    static final int MAX_CONSECUTIVE_FAILURES = 3;

    private static final Field SUMMARY = new Field("summary", 120, true);
    private static final Field DESCRIPTION = new Field("description", 1_500, false);
    private static final Field OVERVIEW = new Field("overview", 3_000, false);
    private static final List<Layer> COMPONENT_ORDER =
            List.of(Layer.CONTROLLER, Layer.SERVICE, Layer.REPOSITORY, Layer.DTO, Layer.ENTITY);

    /** Outcome counters surfaced to the user so cost and degradation are visible. */
    public record Stats(boolean aiEnabled, int paidCalls, int cacheHits, int failures, int rejected,
                        int skippedByBudget, boolean aborted, String lastError) {
    }

    public record Result(DocumentationTexts texts, Stats stats) {
    }

    private final LlmPort llm;
    private final PromptAssembler assembler;
    private final int maxPaidCalls;
    private final DeterministicTexts deterministic = new DeterministicTexts();
    private final LlmResponseParser parser = new LlmResponseParser();

    private int paidCalls;
    private int cacheHits;
    private int failures;
    private int consecutiveFailures;
    private int rejected;
    private int skipped;
    private boolean aborted;
    private String lastError = "";

    /** AI disabled: deterministic texts only. */
    public static DescriptionEnricher deterministicOnly() {
        return new DescriptionEnricher(null, null, 0);
    }

    public DescriptionEnricher(LlmPort llm, PromptAssembler assembler, int maxPaidCalls) {
        if (llm != null) {
            Objects.requireNonNull(assembler, "assembler is required when an LLM is configured");
        }
        if (maxPaidCalls < 0) {
            throw new IllegalArgumentException("maxPaidCalls must be >= 0");
        }
        this.llm = llm;
        this.assembler = assembler;
        this.maxPaidCalls = maxPaidCalls;
    }

    public Result enrich(ProjectModel model, List<BusinessRule> rules) {
        Map<String, EndpointText> endpoints = new LinkedHashMap<>();
        model.endpoints().forEach(e -> endpoints.put(e.id(), deterministic.endpoint(e)));
        Map<String, String> components = new LinkedHashMap<>();
        String overview = deterministic.architectureOverview(model);

        if (llm != null) {
            Optional<Map<String, String>> arch = ask(assembler.architecturePrompt(model, rules), OVERVIEW);
            if (arch.isPresent()) {
                overview = arch.get().get(OVERVIEW.key());
            }
            for (Endpoint endpoint : model.endpoints()) {
                ask(assembler.endpointPrompt(model, endpoint, rules), SUMMARY, DESCRIPTION).ifPresent(answer -> {
                    EndpointText fallback = endpoints.get(endpoint.id());
                    endpoints.put(endpoint.id(), new EndpointText(
                            answer.getOrDefault(SUMMARY.key(), fallback.summary()),
                            answer.getOrDefault(DESCRIPTION.key(), fallback.description())));
                });
            }
            for (Layer layer : COMPONENT_ORDER) {
                for (CodeUnit unit : model.unitsIn(layer)) {
                    ask(assembler.componentPrompt(model, unit, rules), DESCRIPTION)
                            .ifPresent(answer -> components.put(unit.qualifiedName(), answer.get(DESCRIPTION.key())));
                }
            }
        }
        Stats stats = new Stats(llm != null, paidCalls, cacheHits, failures, rejected, skipped, aborted, lastError);
        return new Result(new DocumentationTexts(components, endpoints, overview), stats);
    }

    private Optional<Map<String, String>> ask(LlmRequest request, Field... fields) {
        Optional<LlmResponse> response = obtain(request);
        if (response.isEmpty()) {
            return Optional.empty();
        }
        Optional<Map<String, String>> parsed = parser.parse(response.get().text(), fields);
        if (parsed.isEmpty()) {
            rejected++;
            llm.discard(request);
        }
        return parsed;
    }

    private Optional<LlmResponse> obtain(LlmRequest request) {
        if (aborted || paidCalls >= maxPaidCalls) {
            Optional<LlmResponse> cached = llm.cached(request);
            if (cached.isPresent()) {
                cacheHits++;
            } else {
                skipped++;
            }
            return cached;
        }
        try {
            LlmResponse response = llm.complete(request);
            consecutiveFailures = 0;
            if (response.fromCache()) {
                cacheHits++;
            } else {
                paidCalls++;
            }
            return Optional.of(response);
        } catch (LlmException e) {
            failures++;
            lastError = e.getMessage();
            if (++consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                // Likely a systemic problem (bad key, quota, outage): stop paying for timeouts.
                aborted = true;
            }
            return Optional.empty();
        }
    }
}
