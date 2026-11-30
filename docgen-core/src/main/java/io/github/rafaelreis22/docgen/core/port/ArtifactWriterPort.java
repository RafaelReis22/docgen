package io.github.rafaelreis22.docgen.core.port;

import io.github.rafaelreis22.docgen.core.domain.DocArtifact;

import java.nio.file.Path;
import java.util.List;

/** Final Delivery: persists generated artifacts. Must refuse paths escaping {@code outputDir}. */
public interface ArtifactWriterPort {

    void write(Path outputDir, List<DocArtifact> artifacts);
}
