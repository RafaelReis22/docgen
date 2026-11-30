package io.github.rafaelreis22.docgen.core.domain;

import java.util.List;
import java.util.Objects;

/** A public method signature plus its documentation. Bodies are intentionally not stored. */
public record MethodInfo(String name,
                         TypeName returnType,
                         List<ParameterInfo> parameters,
                         String javadoc,
                         List<String> annotations) {

    public MethodInfo {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(returnType, "returnType");
        parameters = List.copyOf(parameters);
        javadoc = javadoc == null ? "" : javadoc;
        annotations = List.copyOf(annotations);
    }

    public String signature() {
        StringBuilder sb = new StringBuilder();
        sb.append(returnType).append(' ').append(name).append('(');
        for (int i = 0; i < parameters.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(parameters.get(i).type()).append(' ').append(parameters.get(i).name());
        }
        return sb.append(')').toString();
    }
}
