package io.github.rafaelreis22.docgen.core.domain;

/** Application layers recognised by the static analysis engine. */
public enum Layer {
    CONTROLLER("Controllers"),
    SERVICE("Services"),
    REPOSITORY("Repositories"),
    DTO("Data Transfer Objects"),
    ENTITY("Entities/Models"),
    OTHER("Other");

    private final String displayName;

    Layer(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** Layers whose types describe data shapes (request/response payloads or persistence). */
    public boolean isDataSchema() {
        return this == DTO || this == ENTITY;
    }
}
