package io.github.rafaelreis22.docgen.core.render;

import io.github.rafaelreis22.docgen.core.TestModels;
import io.github.rafaelreis22.docgen.core.domain.BusinessRule;
import io.github.rafaelreis22.docgen.core.domain.DocArtifact;
import io.github.rafaelreis22.docgen.core.domain.DocumentationTexts;
import io.github.rafaelreis22.docgen.core.domain.DocumentationTexts.EndpointText;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkdownRendererTest {

    private final ProjectModel model = TestModels.shop();

    private Map<String, String> render(DocumentationTexts texts) {
        List<BusinessRule> rules = new ArrayList<>(model.codeRules());
        rules.add(new BusinessRule(BusinessRule.Origin.DOCUMENT, "business-rules.md", "SKUs are unique per tenant."));
        return new MarkdownRenderer().render(model, texts, rules).stream()
                .collect(Collectors.toMap(DocArtifact::relativePath, DocArtifact::content));
    }

    @Test
    void producesIndexApiReferenceAndTechnicalDocs() {
        Map<String, String> files = render(new DocumentationTexts(Map.of(), Map.of(), ""));

        assertEquals(List.of(ArtifactPaths.INDEX, ArtifactPaths.API_REFERENCE, ArtifactPaths.TECHNICAL),
                files.keySet().stream().sorted().toList());
        assertTrue(files.get(ArtifactPaths.INDEX).contains("| Endpoints | 4 |"));
    }

    @Test
    void escapesTableCellsSoAiTextCannotBreakTheLayout() {
        Map<String, String> files = render(new DocumentationTexts(Map.of(),
                Map.of("POST /items", new EndpointText("Creates | items\nnow", "")), ""));

        assertTrue(files.get(ArtifactPaths.API_REFERENCE).contains("| Creates \\| items now |"));
    }

    @Test
    void listsSchemasTransitivelyReachableFromTheApi() {
        String api = render(new DocumentationTexts(Map.of(), Map.of(), "")).get(ArtifactPaths.API_REFERENCE);

        assertTrue(api.contains("### `CreateItem`"));
        assertTrue(api.contains("### `ItemDto`"));
        assertTrue(api.contains("### `ItemStatus`"), "enum referenced from ItemDto.status must be listed");
        assertTrue(api.contains("Values: `ACTIVE`, `RETIRED`"));
    }

    @Test
    void separatesDocumentedRulesFromRulesDetectedInCode() {
        String technical = render(new DocumentationTexts(Map.of("shop.ItemService", "Handles items."), Map.of(), ""))
                .get(ArtifactPaths.TECHNICAL);

        assertTrue(technical.contains("Handles items."));
        assertTrue(technical.contains("### Documented by the team\n\n- SKUs are unique per tenant."));
        assertTrue(technical.contains("| `ItemService.create` | Throws `DuplicateSku` when `exists` |"));
        assertTrue(technical.contains("Rules enforced here:"));
    }

    @Test
    void codeSpansSurviveBackticks() {
        assertEquals("`` `x` ``", Md.code("`x`"));
        assertEquals("`a`", Md.code("a"));
    }
}
