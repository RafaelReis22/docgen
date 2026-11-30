package io.github.rafaelreis22.docgen.core.application;

import io.github.rafaelreis22.docgen.core.domain.DocumentationTexts.EndpointText;
import io.github.rafaelreis22.docgen.core.domain.Endpoint;
import io.github.rafaelreis22.docgen.core.domain.Layer;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;

import java.util.ArrayList;
import java.util.List;

/**
 * Prose produced without any model call. Used when AI is disabled, over budget, failing,
 * or when the model's answer is rejected — so the pipeline always yields complete docs.
 */
public final class DeterministicTexts {

    public EndpointText endpoint(Endpoint endpoint) {
        String javadoc = endpoint.handler().javadoc().replaceAll("\\s+", " ").strip();
        String summary = javadoc.isEmpty() ? humanize(endpoint.handler().name()) : firstSentence(javadoc);
        String description = javadoc.equals(summary) ? "" : javadoc;
        return new EndpointText(summary, description);
    }

    public String architectureOverview(ProjectModel model) {
        List<String> parts = new ArrayList<>();
        for (Layer layer : Layer.values()) {
            int count = model.unitsIn(layer).size();
            if (count > 0 && layer != Layer.OTHER) {
                parts.add(count + " " + layer.displayName().toLowerCase());
            }
        }
        if (parts.isEmpty()) {
            return "";
        }
        return model.name() + " is organised in layers: " + String.join(", ", parts) + ". It exposes "
                + model.endpoints().size() + " HTTP endpoint" + (model.endpoints().size() == 1 ? "" : "s") + ".";
    }

    /** {@code findAllByStatus} becomes {@code Find all by status}. */
    static String humanize(String methodName) {
        String spaced = methodName.replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase();
        return spaced.isEmpty() ? spaced : Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    private static String firstSentence(String text) {
        int end = text.indexOf(". ");
        return end < 0 ? text : text.substring(0, end + 1);
    }
}
