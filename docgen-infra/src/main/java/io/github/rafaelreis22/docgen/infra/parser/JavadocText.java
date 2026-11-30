package io.github.rafaelreis22.docgen.infra.parser;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Splits a raw doc comment into its description and {@code @param} texts, as plain text. */
record JavadocText(String description, Map<String, String> params) {

    private static final Pattern INLINE_TAG = Pattern.compile("\\{@(?:code|link|linkplain|literal|value)\\s+([^}]*)}");
    private static final Pattern HTML_TAG = Pattern.compile("</?[a-zA-Z][^>]*>");
    private static final Pattern PARAM_TAG = Pattern.compile("^@param\\s+(\\S+)\\s*(.*)$", Pattern.DOTALL);

    static final JavadocText EMPTY = new JavadocText("", Map.of());

    JavadocText {
        params = Map.copyOf(params);
    }

    static JavadocText parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return EMPTY;
        }
        String text = INLINE_TAG.matcher(raw).replaceAll(m -> Matcher.quoteReplacement(m.group(1).trim()));
        text = HTML_TAG.matcher(text).replaceAll(" ");

        // Block tags start at the beginning of a line.
        String[] blocks = text.split("(?m)^\\s*(?=@[a-zA-Z])");
        String description = normalize(blocks[0]);
        Map<String, String> params = new LinkedHashMap<>();
        for (int i = 1; i < blocks.length; i++) {
            Matcher param = PARAM_TAG.matcher(blocks[i].strip());
            if (param.matches()) {
                params.put(param.group(1), normalize(param.group(2)));
            }
        }
        return new JavadocText(description, params);
    }

    private static String normalize(String text) {
        return text.replaceAll("\\s+", " ").strip();
    }
}
