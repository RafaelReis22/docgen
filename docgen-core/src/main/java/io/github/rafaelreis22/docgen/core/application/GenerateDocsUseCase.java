package io.github.rafaelreis22.docgen.core.application;

import io.github.rafaelreis22.docgen.core.application.ai.DescriptionEnricher;
import io.github.rafaelreis22.docgen.core.domain.BusinessRule;
import io.github.rafaelreis22.docgen.core.domain.DocArtifact;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;
import io.github.rafaelreis22.docgen.core.port.ArtifactWriterPort;
import io.github.rafaelreis22.docgen.core.port.BusinessRulesSourcePort;
import io.github.rafaelreis22.docgen.core.port.CodeParserPort;
import io.github.rafaelreis22.docgen.core.render.MarkdownRenderer;
import io.github.rafaelreis22.docgen.core.render.MermaidRenderer;
import io.github.rafaelreis22.docgen.core.render.OpenApiRenderer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Orchestrates the pipeline from the video's diagram:
 * Static Analysis → Code Extractor → AI Processing → Final Delivery.
 */
public final class GenerateDocsUseCase {

    private final CodeParserPort parser;
    private final BusinessRulesSourcePort rulesSource;
    private final ArtifactWriterPort writer;
    private final Supplier<DescriptionEnricher> enricherFactory;
    private final OpenApiRenderer openApiRenderer = new OpenApiRenderer();
    private final MarkdownRenderer markdownRenderer = new MarkdownRenderer();
    private final MermaidRenderer mermaidRenderer = new MermaidRenderer();

    /**
     * @param enricherFactory a fresh enricher per run, since enrichers hold per-run counters
     */
    public GenerateDocsUseCase(CodeParserPort parser,
                               BusinessRulesSourcePort rulesSource,
                               ArtifactWriterPort writer,
                               Supplier<DescriptionEnricher> enricherFactory) {
        this.parser = Objects.requireNonNull(parser, "parser");
        this.rulesSource = Objects.requireNonNull(rulesSource, "rulesSource");
        this.writer = Objects.requireNonNull(writer, "writer");
        this.enricherFactory = Objects.requireNonNull(enricherFactory, "enricherFactory");
    }

    public GenerationReport execute(GenerationRequest request) {
        ProjectModel model = parser.parse(request.sourceRoot(), request.projectName());

        List<BusinessRule> rules = new ArrayList<>(rulesSource.load(request.sourceRoot()));
        rules.addAll(model.codeRules());

        DescriptionEnricher.Result enriched = enricherFactory.get().enrich(model, rules);

        List<DocArtifact> artifacts = new ArrayList<>();
        artifacts.add(openApiRenderer.render(model, enriched.texts()));
        artifacts.add(mermaidRenderer.render(model, enriched.texts()));
        artifacts.addAll(markdownRenderer.render(model, enriched.texts(), rules));

        writer.write(request.outputDir(), artifacts);

        return new GenerationReport(model.units().size(), model.endpoints().size(), rules.size(),
                artifacts.stream().map(DocArtifact::relativePath).toList(), enriched.stats());
    }
}
