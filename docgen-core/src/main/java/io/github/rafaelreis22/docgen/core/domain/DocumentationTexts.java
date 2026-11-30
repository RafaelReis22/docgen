package io.github.rafaelreis22.docgen.core.domain;

import java.util.Map;
import java.util.Objects;

/**
 * The only part of the output the LLM is allowed to influence: free-text prose.
 * Structure (paths, parameters, schemas, diagrams) always comes from {@link ProjectModel}.
 *
 * @param components keyed by {@link CodeUnit#qualifiedName()}
 * @param endpoints  keyed by {@link Endpoint#id()}
 */
public record DocumentationTexts(Map<String, String> components,
                                 Map<String, EndpointText> endpoints,
                                 String architectureOverview) {

    public record EndpointText(String summary, String description) {
        public EndpointText {
            summary = summary == null ? "" : summary;
            description = description == null ? "" : description;
        }
    }

    public DocumentationTexts {
        components = Map.copyOf(components);
        endpoints = Map.copyOf(endpoints);
        architectureOverview = architectureOverview == null ? "" : architectureOverview;
    }

    public String componentOf(CodeUnit unit) {
        return components.getOrDefault(unit.qualifiedName(), "");
    }

    public EndpointText endpointOf(Endpoint endpoint) {
        return Objects.requireNonNullElse(endpoints.get(endpoint.id()), new EndpointText("", ""));
    }
}
