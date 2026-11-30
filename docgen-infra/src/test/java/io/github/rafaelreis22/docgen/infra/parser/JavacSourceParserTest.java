package io.github.rafaelreis22.docgen.infra.parser;

import io.github.rafaelreis22.docgen.core.domain.BusinessRule;
import io.github.rafaelreis22.docgen.core.domain.CodeUnit;
import io.github.rafaelreis22.docgen.core.domain.Endpoint;
import io.github.rafaelreis22.docgen.core.domain.FieldInfo;
import io.github.rafaelreis22.docgen.core.domain.Layer;
import io.github.rafaelreis22.docgen.core.domain.ParamSource;
import io.github.rafaelreis22.docgen.core.domain.ParameterInfo;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;
import io.github.rafaelreis22.docgen.core.domain.UnitKind;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Characterization against the bundled example project (examples/sample-api). */
class JavacSourceParserTest {

    private static final Path SAMPLE = Path.of("..", "examples", "sample-api");

    private final ProjectModel model = new JavacSourceParser().parse(SAMPLE, "sample-api");

    private CodeUnit unit(String name) {
        return model.findUnit(name).orElseThrow(() -> new AssertionError("missing unit " + name));
    }

    private Endpoint endpoint(String id) {
        return model.endpoints().stream().filter(e -> e.id().equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError("missing endpoint " + id));
    }

    @Test
    void classifiesEveryTypeIntoItsLayer() {
        Map<Layer, List<String>> byLayer = model.units().stream().collect(Collectors.groupingBy(CodeUnit::layer,
                Collectors.mapping(CodeUnit::simpleName, Collectors.toList())));

        assertEquals(List.of("CustomerController", "OrderController"), byLayer.get(Layer.CONTROLLER));
        assertEquals(List.of("CustomerService", "OrderService"), byLayer.get(Layer.SERVICE));
        assertEquals(List.of("CustomerRepository", "OrderRepository"), byLayer.get(Layer.REPOSITORY));
        assertEquals(List.of("CreateOrderRequest", "CustomerResponse", "OrderItemRequest", "OrderResponse"),
                byLayer.get(Layer.DTO));
        assertEquals(List.of("Customer", "Order", "OrderItem", "OrderStatus"), byLayer.get(Layer.ENTITY));
    }

    @Test
    void ignoresTestSources() {
        assertTrue(model.endpoints().stream().noneMatch(e -> e.path().contains("should-not-be-documented")));
        assertTrue(model.units().stream().noneMatch(u -> u.sourceFile().contains("src/test")));
    }

    @Test
    void extractsEndpointsWithPathsMethodsAndStatuses() {
        assertEquals(List.of("DELETE /api/orders/{id}", "GET /api/customers/{id}", "GET /api/orders",
                        "GET /api/orders/{id}", "PATCH /api/orders/{id}/cancel", "POST /api/orders"),
                model.endpoints().stream().map(Endpoint::id).sorted().toList());
        assertEquals(201, endpoint("POST /api/orders").successStatus());
        assertEquals(204, endpoint("DELETE /api/orders/{id}").successStatus());
        assertEquals(200, endpoint("GET /api/orders/{id}").successStatus());
        assertEquals("ResponseEntity<OrderResponse>", endpoint("GET /api/orders/{id}").responseType().toString());
    }

    @Test
    void bindsHandlerParametersLikeSpringMvc() {
        List<ParameterInfo> list = endpoint("GET /api/orders").handler().parameters();
        assertEquals(ParamSource.QUERY, list.get(0).source());
        assertFalse(list.get(0).required(), "required = false");
        assertEquals("page_size", list.get(1).externalName());
        assertFalse(list.get(1).required(), "defaultValue makes it optional");
        assertEquals("[@Max(value=100)]", list.get(1).constraints().toString());

        List<ParameterInfo> create = endpoint("POST /api/orders").handler().parameters();
        assertEquals(ParamSource.BODY, create.get(0).source());
        assertEquals(ParamSource.HEADER, create.get(1).source());
        assertEquals("Idempotency-Key", create.get(1).externalName());

        ParameterInfo cancelId = endpoint("PATCH /api/orders/{id}/cancel").handler().parameters().getFirst();
        assertEquals("orderId", cancelId.name());
        assertEquals("id", cancelId.externalName(), "@PathVariable(\"id\") renames the variable");
    }

    @Test
    void readsRecordComponentsWithConstraintsAndParamJavadoc() {
        CodeUnit request = unit("CreateOrderRequest");
        FieldInfo customerId = request.fields().getFirst();
        FieldInfo items = request.fields().get(1);

        assertEquals(UnitKind.RECORD, request.kind());
        assertEquals("Payload to place an order.", request.javadoc());
        assertTrue(customerId.required());
        assertEquals("the customer placing the order", customerId.javadoc());
        assertEquals("List<OrderItemRequest>", items.type().toString(), "type-use @Valid is stripped");
        assertEquals("[@NotEmpty, @Size(max=50)]", items.constraints().toString());

        FieldInfo sku = unit("OrderItemRequest").fields().getFirst();
        assertEquals("^[A-Z]{3}-\\d{4}$", sku.constraints().get(1).attribute("regexp").orElseThrow());
    }

    @Test
    void readsEnumConstantsAndSkipsStaticFields() {
        assertEquals(List.of("PLACED", "PAID", "SHIPPED", "CANCELLED"), unit("OrderStatus").enumConstants());
        assertTrue(unit("OrderService").fields().stream().noneMatch(f -> f.name().equals("MAX_ORDER_TOTAL")));
    }

    @Test
    void recordsInjectedDependencies() {
        assertTrue(unit("OrderController").dependencies().contains("OrderService"));
        assertTrue(unit("OrderService").dependencies().containsAll(List.of("OrderRepository", "CustomerRepository")));
    }

    @Test
    void extractsBusinessRulesFromGuardedThrows() {
        List<String> rules = model.codeRules().stream().map(r -> r.location() + " " + r.text()).toList();

        assertTrue(rules.contains("OrderService.cancel Throws `BusinessException` (\"Shipped orders cannot be cancelled\")"
                + " when `order.getStatus() == OrderStatus.SHIPPED`"));
        assertTrue(rules.contains("OrderService.load Throws `NotFoundException` (\"Order not found\")"
                + " when `orderRepository.findById(id)` finds nothing"));
        assertTrue(model.codeRules().stream().allMatch(r -> r.origin() == BusinessRule.Origin.CODE));
        assertEquals(6, model.codeRules().size());
    }

    @Test
    void outputIsDeterministic() {
        ProjectModel again = new JavacSourceParser().parse(SAMPLE, "sample-api");
        assertEquals(model, again);
    }
}
