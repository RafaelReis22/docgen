package io.github.rafaelreis22.docgen.core.domain;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** A Bean Validation style annotation, e.g. {@code @Size(min = 1, max = 50)}. */
public record Constraint(String name, Map<String, String> attributes) {

    private static final Set<String> REQUIRED_MARKERS = Set.of("NotNull", "NotBlank", "NotEmpty");

    public Constraint {
        Objects.requireNonNull(name, "name");
        attributes = Map.copyOf(attributes);
    }

    public static Constraint of(String name) {
        return new Constraint(name, Map.of());
    }

    public boolean marksRequired() {
        return REQUIRED_MARKERS.contains(name);
    }

    public Optional<String> attribute(String key) {
        return Optional.ofNullable(attributes.get(key));
    }

    @Override
    public String toString() {
        if (attributes.isEmpty()) {
            return "@" + name;
        }
        StringBuilder sb = new StringBuilder("@").append(name).append('(');
        attributes.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> sb.append(e.getKey()).append('=').append(e.getValue()).append(", "));
        sb.setLength(sb.length() - 2);
        return sb.append(')').toString();
    }
}
