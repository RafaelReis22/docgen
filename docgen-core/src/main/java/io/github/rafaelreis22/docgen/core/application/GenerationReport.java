package io.github.rafaelreis22.docgen.core.application;

import io.github.rafaelreis22.docgen.core.application.ai.DescriptionEnricher;

import java.util.List;

public record GenerationReport(int units,
                               int endpoints,
                               int businessRules,
                               List<String> artifacts,
                               DescriptionEnricher.Stats ai) {

    public GenerationReport {
        artifacts = List.copyOf(artifacts);
    }
}
