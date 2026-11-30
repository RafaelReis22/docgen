package io.github.rafaelreis22.docgen.core.application;

import java.nio.file.Path;
import java.util.Objects;

public record GenerationRequest(Path sourceRoot, Path outputDir, String projectName) {

    public GenerationRequest {
        Objects.requireNonNull(sourceRoot, "sourceRoot");
        Objects.requireNonNull(outputDir, "outputDir");
        if (projectName == null || projectName.isBlank()) {
            Path fileName = sourceRoot.toAbsolutePath().normalize().getFileName();
            projectName = fileName == null ? "project" : fileName.toString();
        }
    }
}
