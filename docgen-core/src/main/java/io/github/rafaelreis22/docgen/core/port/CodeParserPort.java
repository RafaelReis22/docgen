package io.github.rafaelreis22.docgen.core.port;

import io.github.rafaelreis22.docgen.core.domain.ProjectModel;

import java.nio.file.Path;

/** Static Analysis Engine + Code Extractor: turns a source tree into a {@link ProjectModel}. */
public interface CodeParserPort {

    ProjectModel parse(Path sourceRoot, String projectName);
}
