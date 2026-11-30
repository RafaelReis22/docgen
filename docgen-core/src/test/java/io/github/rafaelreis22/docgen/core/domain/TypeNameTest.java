package io.github.rafaelreis22.docgen.core.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TypeNameTest {

    @Test
    void parsesNestedGenerics() {
        TypeName type = TypeName.parse("java.util.Map<String, List<com.acme.OrderDto>>");

        assertEquals("Map", type.simpleName());
        assertEquals(2, type.arguments().size());
        assertEquals("OrderDto", type.arguments().get(1).arguments().getFirst().simpleName());
        assertEquals("Map<String, List<OrderDto>>", type.toString());
    }

    @Test
    void stripsTypeUseAnnotationsAndWildcards() {
        assertEquals("List<Item>", TypeName.parse("List<@Valid Item>").toString());
        assertEquals("List<Number>", TypeName.parse("List<? extends Number>").toString());
        assertEquals("List<Object>", TypeName.parse("List<? super Integer>").toString());
        assertEquals("Object", TypeName.parse("@jakarta.validation.constraints.Size(max = 3) Object").toString());
    }

    @Test
    void detectsArraysAndVarargs() {
        assertTrue(TypeName.parse("byte[]").array());
        TypeName varargs = TypeName.parse("String...");
        assertTrue(varargs.array());
        assertEquals("String", varargs.name());
        assertFalse(TypeName.parse("String").array());
    }

    @Test
    void recognisesVoid() {
        assertTrue(TypeName.parse("void").isVoid());
        assertTrue(TypeName.parse("java.lang.Void").isVoid());
        assertFalse(TypeName.parse("Voidable").isVoid());
    }

    @Test
    void neverFailsOnMalformedInput() {
        assertEquals("Object", TypeName.parse("").toString());
        assertEquals("Object", TypeName.parse(null).toString());
        assertEquals("List<Object>", TypeName.parse("List<<>").toString());
        assertEquals("Map<A, B>", TypeName.parse("Map<A, B").toString());
    }
}
