package io.github.rafaelreis22.docgen.core.render;

import io.github.rafaelreis22.docgen.core.TestModels;
import io.github.rafaelreis22.docgen.core.domain.DocumentationTexts;
import io.github.rafaelreis22.docgen.core.domain.DocumentationTexts.EndpointText;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SuppressWarnings("unchecked")
class OpenApiRendererTest {

    private final ProjectModel model = TestModels.shop();
    private final DocumentationTexts texts = new DocumentationTexts(Map.of(),
            Map.of("POST /items", new EndpointText("Creates an item", "Long description")), "");

    private Map<String, Object> document() {
        String yaml = new OpenApiRenderer().render(model, texts).content();
        return new Yaml().load(yaml);
    }

    @Test
    void producesOpenApi31DocumentThatRoundTripsThroughYaml() {
        Map<String, Object> doc = document();

        assertEquals("3.1.0", doc.get("openapi"));
        Map<String, Object> paths = (Map<String, Object>) doc.get("paths");
        assertEquals(List.of("/items", "/items/{id}", "/items/{id}/{version}"), new ArrayList<>(paths.keySet()));
    }

    @Test
    void mapsParametersBodyAndStatusFromTheModel() {
        Map<String, Object> post = operation("/items", "post");

        assertEquals("Creates an item", post.get("summary"));
        Map<String, Object> header = ((List<Map<String, Object>>) post.get("parameters")).getFirst();
        assertEquals("X-Tenant", header.get("name"));
        assertEquals("header", header.get("in"));

        Map<String, Object> body = (Map<String, Object>) post.get("requestBody");
        assertEquals("#/components/schemas/CreateItem", schemaOf(body).get("$ref"));

        Map<String, Object> responses = (Map<String, Object>) post.get("responses");
        Map<String, Object> created = (Map<String, Object>) responses.get("201");
        // ResponseEntity<ItemDto> is unwrapped to ItemDto.
        assertEquals("#/components/schemas/ItemDto", schemaOf(created).get("$ref"));
    }

    @Test
    void appliesValidationConstraintsToParameters() {
        Map<String, Object> get = operation("/items/{id}", "get");
        Map<String, Object> id = ((List<Map<String, Object>>) get.get("parameters")).getFirst();
        Map<String, Object> schema = (Map<String, Object>) id.get("schema");

        assertEquals("id", id.get("name"));
        assertEquals(true, id.get("required"));
        assertEquals("integer", schema.get("type"));
        assertEquals(0, schema.get("exclusiveMinimum"));

        Map<String, Object> search = operation("/items", "get");
        List<Map<String, Object>> params = (List<Map<String, Object>>) search.get("parameters");
        assertEquals(1, params.size(), "framework-injected parameters must not be documented");
        assertEquals(40, ((Map<String, Object>) params.getFirst().get("schema")).get("maxLength"));
    }

    @Test
    void declaresEveryPathTemplateVariableEvenWhenNotBoundByAParameter() {
        Map<String, Object> delete = operation("/items/{id}/{version}", "delete");
        List<Map<String, Object>> params = (List<Map<String, Object>>) delete.get("parameters");

        assertEquals(List.of("id", "version"), params.stream().map(p -> p.get("name")).toList());
        Map<String, Object> noContent = (Map<String, Object>) ((Map<String, Object>) delete.get("responses")).get("204");
        assertFalse(noContent.containsKey("content"));
    }

    @Test
    void emitsOnlyReachableSchemasAndEveryRefResolves() {
        Map<String, Object> doc = document();
        Map<String, Object> schemas = (Map<String, Object>) ((Map<String, Object>) doc.get("components")).get("schemas");

        assertEquals(List.of("CreateItem", "ItemDto", "ItemStatus"), new ArrayList<>(schemas.keySet()));
        for (String ref : collectRefs(doc, new ArrayList<>())) {
            String name = ref.substring(SchemaMapper.REF_PREFIX.length());
            assertTrue(schemas.containsKey(name), "dangling $ref " + ref);
        }
    }

    @Test
    void translatesBeanValidationIntoJsonSchema() {
        Map<String, Object> createItem = schema("CreateItem");
        Map<String, Object> properties = (Map<String, Object>) createItem.get("properties");
        Map<String, Object> sku = (Map<String, Object>) properties.get("sku");
        Map<String, Object> price = (Map<String, Object>) properties.get("price");
        Map<String, Object> tags = (Map<String, Object>) properties.get("tags");

        assertEquals(List.of("sku", "price"), createItem.get("required"));
        assertEquals("^[A-Z]+$", sku.get("pattern"));
        assertEquals(1, sku.get("minLength"));
        assertEquals("Stock keeping unit", sku.get("description"));
        assertEquals(0.01, price.get("minimum"));
        assertEquals("array", tags.get("type"));
        assertEquals(5, tags.get("maxItems"));

        Map<String, Object> status = schema("ItemStatus");
        assertEquals(List.of("ACTIVE", "RETIRED"), status.get("enum"));
        Map<String, Object> attributes = (Map<String, Object>) ((Map<String, Object>) schema("ItemDto").get("properties")).get("attributes");
        assertEquals("integer", ((Map<String, Object>) attributes.get("additionalProperties")).get("type"));
    }

    @Test
    void outputIsDeterministic() {
        String first = new OpenApiRenderer().render(model, texts).content();
        String second = new OpenApiRenderer().render(model, texts).content();
        assertEquals(first, second);
    }

    private Map<String, Object> operation(String path, String method) {
        return (Map<String, Object>) ((Map<String, Object>) ((Map<String, Object>) document().get("paths")).get(path)).get(method);
    }

    private Map<String, Object> schema(String name) {
        Map<String, Object> components = (Map<String, Object>) document().get("components");
        return (Map<String, Object>) ((Map<String, Object>) components.get("schemas")).get(name);
    }

    private static Map<String, Object> schemaOf(Map<String, Object> withContent) {
        Map<String, Object> content = (Map<String, Object>) withContent.get("content");
        return (Map<String, Object>) ((Map<String, Object>) content.get("application/json")).get("schema");
    }

    private static List<String> collectRefs(Object node, List<String> into) {
        if (node instanceof Map<?, ?> map) {
            map.forEach((key, value) -> {
                if ("$ref".equals(key)) {
                    into.add((String) value);
                } else {
                    collectRefs(value, into);
                }
            });
        } else if (node instanceof List<?> list) {
            list.forEach(item -> collectRefs(item, into));
        }
        return into;
    }
}
