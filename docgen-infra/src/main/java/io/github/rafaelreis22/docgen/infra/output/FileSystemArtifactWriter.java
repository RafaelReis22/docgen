package io.github.rafaelreis22.docgen.infra.output;

import io.github.rafaelreis22.docgen.core.domain.DocArtifact;
import io.github.rafaelreis22.docgen.core.port.ArtifactWriterPort;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Writes artifacts as UTF-8 files, refusing any path that would escape the output directory. */
public final class FileSystemArtifactWriter implements ArtifactWriterPort {

    @Override
    public void write(Path outputDir, List<DocArtifact> artifacts) {
        Path root = outputDir.toAbsolutePath().normalize();
        // Validate everything first so a bad artifact never leaves a half-written output.
        List<Path> targets = artifacts.stream().map(a -> resolve(root, a.relativePath())).toList();
        try {
            for (int i = 0; i < artifacts.size(); i++) {
                Path target = targets.get(i);
                Files.createDirectories(target.getParent());
                Files.writeString(target, artifacts.get(i).content(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write documentation to " + root, e);
        }
    }

    static Path resolve(Path root, String relativePath) {
        Path relative = Path.of(relativePath);
        Path target = root.resolve(relative).normalize();
        if (relative.isAbsolute() || !target.startsWith(root) || target.equals(root)) {
            throw new IllegalArgumentException("Artifact path escapes the output directory: " + relativePath);
        }
        return target;
    }
}
