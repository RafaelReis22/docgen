package io.github.rafaelreis22.docgen.infra.output;

import io.github.rafaelreis22.docgen.core.domain.DocArtifact;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FileSystemArtifactWriterTest {

    @TempDir
    Path tmp;

    private final FileSystemArtifactWriter writer = new FileSystemArtifactWriter();

    @Test
    void writesNestedFilesAsUtf8() throws IOException {
        writer.write(tmp.resolve("out"), List.of(new DocArtifact("api-reference/openapi.yaml", "título: ✓")));

        assertEquals("título: ✓", Files.readString(tmp.resolve("out/api-reference/openapi.yaml")));
    }

    @Test
    void refusesPathTraversalAndWritesNothing() {
        List<DocArtifact> artifacts = List.of(
                new DocArtifact("README.md", "ok"),
                new DocArtifact("../escaped.md", "nope"));

        assertThrows(IllegalArgumentException.class, () -> writer.write(tmp.resolve("out"), artifacts));
        assertFalse(Files.exists(tmp.resolve("escaped.md")));
        assertFalse(Files.exists(tmp.resolve("out/README.md")), "validation happens before any write");
    }

    @Test
    void refusesAbsolutePaths() {
        assertThrows(IllegalArgumentException.class,
                () -> writer.write(tmp, List.of(new DocArtifact(tmp.resolve("abs.md").toString(), "x"))));
    }
}
