package io.github.rafaelreis22.docgen.core.application.ai;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Best-effort removal of credentials before any project text leaves the machine.
 * Defence in depth: prompts are built from signatures and Javadoc, never from method bodies.
 */
public final class SecretRedactor {

    public static final String MASK = "[REDACTED]";

    private record Rule(Pattern pattern, String replacement) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule(Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z ]*PRIVATE KEY-----"), MASK),
            new Rule(Pattern.compile("\\bAKIA[0-9A-Z]{16}\\b"), MASK),
            new Rule(Pattern.compile("\\bgh[pousr]_[A-Za-z0-9]{30,}\\b"), MASK),
            new Rule(Pattern.compile("\\bgithub_pat_[A-Za-z0-9_]{22,}\\b"), MASK),
            new Rule(Pattern.compile("\\bsk-[A-Za-z0-9_-]{20,}"), MASK),
            new Rule(Pattern.compile("\\bxox[baprs]-[A-Za-z0-9-]{10,}"), MASK),
            new Rule(Pattern.compile("\\beyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}"), MASK),
            new Rule(Pattern.compile("(\\b[a-zA-Z][a-zA-Z0-9+.-]*://)[^/\\s:@]+:[^/\\s@]+@"), "$1" + MASK + "@"),
            new Rule(Pattern.compile("(?i)(\\b(?:password|passwd|pwd|secret|api[_-]?key|access[_-]?key|"
                    + "client[_-]?secret|auth[_-]?token|token)\\b\\s*[:=]\\s*)"
                    + "(?:([\"'])[^\"'\\n]{4,}\\2|[^\\s\"',;]{4,})"),
                    "$1" + MASK));

    public String redact(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = text;
        for (Rule rule : RULES) {
            result = rule.pattern().matcher(result).replaceAll(rule.replacement());
        }
        return result;
    }
}
