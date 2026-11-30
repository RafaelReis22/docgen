package io.github.rafaelreis22.docgen.core.application.ai;

import io.github.rafaelreis22.docgen.core.application.ai.LlmResponseParser.Field;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LlmResponseParserTest {

    private static final Field SUMMARY = new Field("summary", 20, true);
    private static final Field DESCRIPTION = new Field("description", 200, false);

    private final LlmResponseParser parser = new LlmResponseParser();

    @Test
    void acceptsJsonWrappedInProseOrCodeFences() {
        Optional<Map<String, String>> result = parser.parse(
                "Sure! ```json\n{\"summary\": \"Lists orders\", \"description\": \"Returns all orders.\"}\n```",
                SUMMARY, DESCRIPTION);

        assertEquals(Map.of("summary", "Lists orders", "description", "Returns all orders."), result.orElseThrow());
    }

    @Test
    void rejectsNonJsonArraysAndMissingKeys() {
        assertTrue(parser.parse("I cannot help with that", SUMMARY).isEmpty());
        assertTrue(parser.parse("[\"summary\"]", SUMMARY).isEmpty());
        assertTrue(parser.parse("{\"other\": \"x\"}", SUMMARY).isEmpty());
        assertTrue(parser.parse("{\"summary\": 42}", SUMMARY).isEmpty());
        assertTrue(parser.parse("{\"summary\": \"   \"}", SUMMARY).isEmpty());
        assertTrue(parser.parse(null, SUMMARY).isEmpty());
    }

    @Test
    void ignoresKeysThatWereNotRequested() {
        Map<String, String> result = parser.parse(
                "{\"summary\": \"Ok\", \"path\": \"/admin\", \"endpoints\": [\"DELETE /all\"]}", SUMMARY).orElseThrow();

        assertEquals(Map.of("summary", "Ok"), result);
    }

    @Test
    void sanitisesDangerousHtmlControlCharsAndLength() {
        String description = parser.parse(
                "{\"description\": \"<script>alert(1)</script>Safe\\u0007 text\\n\\n\\n\\nnext\"}", DESCRIPTION)
                .orElseThrow().get("description");
        assertFalse(description.contains("<script>"));
        assertFalse(description.contains("\u0007"));
        assertEquals("alert(1)Safe text\n\nnext", description);

        String summary = parser.parse("{\"summary\": \"A very long summary\\nthat wraps lines\"}", SUMMARY)
                .orElseThrow().get("summary");
        assertTrue(summary.length() <= SUMMARY.maxLength());
        assertTrue(summary.endsWith("…"));
        assertFalse(summary.contains("\n"));
    }
}
