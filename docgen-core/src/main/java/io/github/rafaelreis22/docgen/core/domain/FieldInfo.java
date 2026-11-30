package io.github.rafaelreis22.docgen.core.domain;

import java.util.List;
import java.util.Objects;

/** A field of a class or a component of a record. */
public record FieldInfo(String name, TypeName type, List<Constraint> constraints, String javadoc) {

    public FieldInfo {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        constraints = List.copyOf(constraints);
        javadoc = javadoc == null ? "" : javadoc;
    }

    public boolean required() {
        return constraints.stream().anyMatch(Constraint::marksRequired);
    }
}
