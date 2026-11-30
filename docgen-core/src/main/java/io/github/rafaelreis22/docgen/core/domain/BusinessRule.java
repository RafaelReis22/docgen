package io.github.rafaelreis22.docgen.core.domain;

import java.util.Objects;

/**
 * A business rule either written by the project owner ({@link Origin#DOCUMENT}) or
 * extracted from code, e.g. a guarded {@code throw} in a service ({@link Origin#CODE}).
 *
 * @param location for CODE rules, {@code Unit.method}; for DOCUMENT rules, the source file name
 */
public record BusinessRule(Origin origin, String location, String text) {

    public enum Origin { DOCUMENT, CODE }

    public BusinessRule {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(text, "text");
        location = location == null ? "" : location;
    }

    /** Whether this rule was found inside the given unit (CODE rules only). */
    public boolean belongsTo(String unitSimpleName) {
        return origin == Origin.CODE && location.startsWith(unitSimpleName + ".");
    }
}
