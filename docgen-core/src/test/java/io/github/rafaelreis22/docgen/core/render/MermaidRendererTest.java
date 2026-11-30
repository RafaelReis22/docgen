package io.github.rafaelreis22.docgen.core.render;

import io.github.rafaelreis22.docgen.core.TestModels;
import io.github.rafaelreis22.docgen.core.domain.CodeUnit;
import io.github.rafaelreis22.docgen.core.domain.DocumentationTexts;
import io.github.rafaelreis22.docgen.core.domain.Layer;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;
import io.github.rafaelreis22.docgen.core.domain.UnitKind;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MermaidRendererTest {

    @Test
    void drawsLayersAsSubgraphsAndOnlyRealDependencies() {
        String diagram = new MermaidRenderer().layerDiagram(TestModels.shop());

        assertTrue(diagram.startsWith("flowchart TB\n"));
        assertTrue(diagram.contains("subgraph CONTROLLER[\"Controllers\"]"));
        assertTrue(diagram.contains("n_ItemController --> n_ItemService"));
        assertTrue(diagram.contains("n_ItemService --> n_ItemRepository"));
        assertFalse(diagram.contains("Principal"), "types outside the project must not become nodes");
    }

    @Test
    void ignoresDependenciesOnUnknownTypesAndSelfReferences() {
        CodeUnit node = TestModels.unit("Node", Layer.ENTITY, UnitKind.CLASS, List.of(), List.of(),
                Set.of("Node", "String", "Ghost"));
        ProjectModel model = new ProjectModel("p", List.of(node), List.of(), List.of());

        String diagram = new MermaidRenderer().layerDiagram(model);

        assertFalse(diagram.contains("-->"));
    }

    @Test
    void sanitisesNodeIds() {
        assertEquals("n_Outer_Inner", MermaidRenderer.nodeId("Outer.Inner"));
        assertEquals("n_A_B", MermaidRenderer.nodeId("A$B"));
    }

    @Test
    void includesOverviewAndRequestFlow() {
        String md = new MermaidRenderer().render(TestModels.shop(),
                new DocumentationTexts(Map.of(), Map.of(), "Layered service.")).content();

        assertTrue(md.contains("Layered service."));
        assertTrue(md.contains("```mermaid\nflowchart TB"));
        assertTrue(md.contains("| `POST /items` | `ItemController` | `ItemService` |"));
    }
}
