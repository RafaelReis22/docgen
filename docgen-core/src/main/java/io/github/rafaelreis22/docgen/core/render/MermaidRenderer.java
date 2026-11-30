package io.github.rafaelreis22.docgen.core.render;

import io.github.rafaelreis22.docgen.core.domain.CodeUnit;
import io.github.rafaelreis22.docgen.core.domain.DocArtifact;
import io.github.rafaelreis22.docgen.core.domain.DocumentationTexts;
import io.github.rafaelreis22.docgen.core.domain.Endpoint;
import io.github.rafaelreis22.docgen.core.domain.Layer;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Architectural Overview. Diagrams are produced from the parsed dependency graph — never by the LLM —
 * so they cannot contain components or arrows that do not exist in the code.
 */
public final class MermaidRenderer {

    public DocArtifact render(ProjectModel model, DocumentationTexts texts) {
        StringBuilder md = new StringBuilder();
        md.append("# Architectural Overview\n\n");
        if (!texts.architectureOverview().isBlank()) {
            md.append(texts.architectureOverview().strip()).append("\n\n");
        }
        md.append("## Layer diagram\n\n");
        md.append("Arrows are dependencies injected through fields or constructors.\n\n");
        md.append("```mermaid\n").append(layerDiagram(model)).append("```\n\n");

        md.append("## Layer inventory\n\n| Layer | Components |\n|---|---|\n");
        for (Layer layer : Layer.values()) {
            List<CodeUnit> units = model.unitsIn(layer);
            if (!units.isEmpty()) {
                md.append("| ").append(layer.displayName()).append(" | ")
                        .append(units.stream().map(u -> Md.code(u.simpleName())).collect(Collectors.joining(", ")))
                        .append(" |\n");
            }
        }

        if (!model.endpoints().isEmpty()) {
            md.append("\n## Request flow\n\n");
            md.append("Which collaborators each endpoint's controller delegates to.\n\n");
            md.append("| Endpoint | Controller | Delegates to |\n|---|---|---|\n");
            for (Endpoint endpoint : model.endpoints()) {
                String delegates = collaborators(model, endpoint.controller()).stream()
                        .map(Md::code).collect(Collectors.joining(", "));
                md.append("| ").append(Md.code(endpoint.id())).append(" | ")
                        .append(Md.code(endpoint.controller())).append(" | ")
                        .append(Md.orDash(delegates)).append(" |\n");
            }
        }
        return new DocArtifact(ArtifactPaths.ARCHITECTURE, md.toString());
    }

    /** Exposed for tests. */
    String layerDiagram(ProjectModel model) {
        StringBuilder sb = new StringBuilder("flowchart TB\n");
        for (Layer layer : Layer.values()) {
            List<CodeUnit> units = model.unitsIn(layer);
            if (units.isEmpty()) {
                continue;
            }
            sb.append("  subgraph ").append(layer.name()).append("[\"").append(layer.displayName()).append("\"]\n");
            for (CodeUnit unit : units) {
                sb.append("    ").append(nodeId(unit.simpleName()))
                        .append("[\"").append(label(unit.simpleName())).append("\"]\n");
            }
            sb.append("  end\n");
        }
        Set<String> edges = new TreeSet<>();
        for (CodeUnit unit : model.units()) {
            for (String dependency : unit.dependencies()) {
                if (!dependency.equals(unit.simpleName()) && model.findUnit(dependency).isPresent()) {
                    edges.add("  " + nodeId(unit.simpleName()) + " --> " + nodeId(dependency) + "\n");
                }
            }
        }
        edges.forEach(sb::append);
        return sb.toString();
    }

    private static Set<String> collaborators(ProjectModel model, String controller) {
        return model.findUnit(controller)
                .map(c -> c.dependencies().stream()
                        .filter(d -> model.findUnit(d).isPresent())
                        .collect(Collectors.toCollection(TreeSet::new)))
                .orElseGet(TreeSet::new);
    }

    static String nodeId(String name) {
        return "n_" + name.replaceAll("[^A-Za-z0-9_]", "_");
    }

    private static String label(String name) {
        return name.replace("\"", "#quot;");
    }
}
