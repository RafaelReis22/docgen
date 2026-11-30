package io.github.rafaelreis22.docgen.core.application.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Turns raw model output into validated text fields. Anything that is not a JSON object with
 * the expected string keys is rejected, so callers fall back to deterministic text.
 */
public final class LlmResponseParser {

    /** Expected key and the maximum length kept for it. */
    public record Field(String key, int maxLength, boolean singleLine) {
    }

    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");
    private static final Pattern DANGEROUS_HTML = Pattern.compile(
            "(?i)</?(script|iframe|object|embed|style|form|input|img|svg|link|meta)\\b[^>]*>");
    private static final Pattern EXCESS_BLANK_LINES = Pattern.compile("\\n{3,}");

    private final ObjectMapper mapper = new ObjectMapper();

    public Optional<Map<String, String>> parse(String raw, Field... fields) {
        if (raw == null) {
            return Optional.empty();
        }
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return Optional.empty();
        }
        JsonNode root;
        try {
            root = mapper.readTree(raw.substring(start, end + 1));
        } catch (JsonProcessingException e) {
            return Optional.empty();
        }
        if (root == null || !root.isObject()) {
            return Optional.empty();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (Field field : fields) {
            JsonNode node = root.get(field.key());
            if (node != null && node.isTextual()) {
                String clean = sanitize(node.asText(), field);
                if (!clean.isBlank()) {
                    result.put(field.key(), clean);
                }
            }
        }
        return result.isEmpty() ? Optional.empty() : Optional.of(result);
    }

    static String sanitize(String text, Field field) {
        String clean = CONTROL_CHARS.matcher(text).replaceAll("");
        clean = DANGEROUS_HTML.matcher(clean).replaceAll("");
        clean = clean.replace("\t", " ");
        clean = field.singleLine() ? clean.replaceAll("\\s*\\n\\s*", " ") : EXCESS_BLANK_LINES.matcher(clean).replaceAll("\n\n");
        clean = clean.strip();
        if (clean.length() > field.maxLength()) {
            int cut = clean.lastIndexOf(' ', field.maxLength() - 1);
            clean = clean.substring(0, cut > field.maxLength() / 2 ? cut : field.maxLength() - 1).strip() + "…";
        }
        return clean;
    }
}
