package io.github.rafaelreis22.docgen.core.domain;

import java.util.List;
import java.util.Objects;

/**
 * A method parameter.
 *
 * @param externalName the name exposed over HTTP (e.g. {@code @RequestParam("page_size")}); equals {@code name} otherwise
 */
public record ParameterInfo(String name,
                            TypeName type,
                            ParamSource source,
                            String externalName,
                            boolean required,
                            List<Constraint> constraints) {

    public ParameterInfo {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(source, "source");
        externalName = externalName == null || externalName.isBlank() ? name : externalName;
        constraints = List.copyOf(constraints);
    }
}
