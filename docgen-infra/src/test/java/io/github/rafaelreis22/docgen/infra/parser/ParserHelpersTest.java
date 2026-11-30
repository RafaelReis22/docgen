package io.github.rafaelreis22.docgen.infra.parser;

import io.github.rafaelreis22.docgen.core.domain.Layer;
import io.github.rafaelreis22.docgen.core.domain.UnitKind;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ParserHelpersTest {

    @Test
    void joinsAndNormalisesPaths() {
        assertEquals("/api/orders", EndpointExtractor.joinPaths("/api/", "/orders/"));
        assertEquals("/api/orders", EndpointExtractor.joinPaths("api", "orders"));
        assertEquals("/", EndpointExtractor.joinPaths("", ""));
        assertEquals("/items/{id}", EndpointExtractor.joinPaths("/items", "{id:\\d+}"));
    }

    @Test
    void parsesJavadocIntoPlainTextAndParams() {
        JavadocText doc = JavadocText.parse("""
                Creates an {@code Order} for a <b>customer</b>.
                  Spans lines.
                @param customerId the {@link Customer} id
                @return the order
                """);

        assertEquals("Creates an Order for a customer . Spans lines.", doc.description());
        assertEquals(Map.of("customerId", "the Customer id"), doc.params());
        assertEquals(JavadocText.EMPTY, JavadocText.parse(null));
    }

    @Test
    void classificationPrefersStereotypesOverNaming() {
        assertEquals(Layer.CONTROLLER, LayerClassifier.classify("OrderResponse", "x.dto", UnitKind.CLASS,
                Set.of("RestController"), List.of()));
        assertEquals(Layer.REPOSITORY, LayerClassifier.classify("Orders", "x", UnitKind.INTERFACE,
                Set.of(), List.of("JpaRepository")));
        assertEquals(Layer.DTO, LayerClassifier.classify("OrderDTO", "x.domain", UnitKind.CLASS, Set.of(), List.of()));
        assertEquals(Layer.ENTITY, LayerClassifier.classify("Money", "x.domain", UnitKind.RECORD, Set.of(), List.of()));
        assertEquals(Layer.DTO, LayerClassifier.classify("Page", "x.util", UnitKind.RECORD, Set.of(), List.of()));
        assertEquals(Layer.OTHER, LayerClassifier.classify("Clock", "x.util", UnitKind.CLASS, Set.of(), List.of()));
    }
}
