package io.github.rafaelreis22.docgen.core.domain;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Output of the Code Extractor: the single source of truth for structure. */
public record ProjectModel(String name, List<CodeUnit> units, List<Endpoint> endpoints, List<BusinessRule> codeRules) {

    public ProjectModel {
        Objects.requireNonNull(name, "name");
        units = List.copyOf(units);
        endpoints = List.copyOf(endpoints);
        codeRules = List.copyOf(codeRules);
    }

    /**
     * Finds a unit by simple name. When two packages declare the same simple name the first
     * one found wins; the parser emits units in a deterministic (path-sorted) order.
     */
    public Optional<CodeUnit> findUnit(String simpleName) {
        return units.stream().filter(u -> u.simpleName().equals(simpleName)).findFirst();
    }

    public List<CodeUnit> unitsIn(Layer layer) {
        return units.stream().filter(u -> u.layer() == layer).toList();
    }
}
