package io.github.rafaelreis22.docgen.core.domain;

import java.util.Objects;

/** A generated file, addressed relative to the output directory. */
public record DocArtifact(String relativePath, String content) {

    public DocArtifact {
        Objects.requireNonNull(relativePath, "relativePath");
        Objects.requireNonNull(content, "content");
    }
}
