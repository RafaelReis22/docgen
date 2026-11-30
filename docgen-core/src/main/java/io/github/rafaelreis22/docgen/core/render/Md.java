package io.github.rafaelreis22.docgen.core.render;

/** Small Markdown helpers shared by the renderers. */
final class Md {

    private Md() {
    }

    /** Escapes text for use inside a table cell: pipes break columns, newlines break rows. */
    static String cell(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        return text.replace("\\", "\\\\").replace("|", "\\|").replaceAll("\\s*\\R\\s*", " ").trim();
    }

    /** Inline code span that stays valid even if the content contains backticks. */
    static String code(String text) {
        String safe = text == null ? "" : text.replaceAll("\\R", " ");
        String fence = safe.contains("`") ? "``" : "`";
        String pad = safe.startsWith("`") || safe.endsWith("`") ? " " : "";
        return fence + pad + safe + pad + fence;
    }

    /** First sentence of a Javadoc/description, for compact listings. */
    static String firstSentence(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String flat = text.replaceAll("\\s+", " ").trim();
        int end = flat.indexOf(". ");
        return end < 0 ? flat : flat.substring(0, end + 1);
    }

    static String orDash(String text) {
        return text == null || text.isBlank() ? "—" : text;
    }
}
