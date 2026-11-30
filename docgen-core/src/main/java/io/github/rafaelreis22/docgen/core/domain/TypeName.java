package io.github.rafaelreis22.docgen.core.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A parsed Java type reference such as {@code List<Map<String, OrderDto>>} or {@code byte[]}.
 * Only the textual shape is modelled; no symbol resolution is performed.
 */
public record TypeName(String name, List<TypeName> arguments, boolean array) {

    private static final Pattern TYPE_ANNOTATION = Pattern.compile("@[\\w.]+(\\([^)]*\\))?\\s*");
    public static final TypeName OBJECT = new TypeName("Object", List.of(), false);
    public static final TypeName VOID = new TypeName("void", List.of(), false);

    public TypeName {
        Objects.requireNonNull(name, "name");
        arguments = List.copyOf(arguments);
    }

    /** Parses a type as written in source code. Wildcards collapse to their bound (or Object). */
    public static TypeName parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return OBJECT;
        }
        String cleaned = TYPE_ANNOTATION.matcher(raw).replaceAll("").trim();
        return new Parser(cleaned).parseType();
    }

    /** Name without package qualifier: {@code java.util.List} becomes {@code List}. */
    public String simpleName() {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? name : name.substring(dot + 1);
    }

    public boolean isVoid() {
        return !array && ("void".equals(name) || "Void".equals(simpleName()));
    }

    public TypeName firstArgumentOr(TypeName fallback) {
        return arguments.isEmpty() ? fallback : arguments.getFirst();
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder(simpleName());
        if (!arguments.isEmpty()) {
            sb.append('<');
            for (int i = 0; i < arguments.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(arguments.get(i));
            }
            sb.append('>');
        }
        if (array) {
            sb.append("[]");
        }
        return sb.toString();
    }

    /** Small recursive-descent parser; tolerant of malformed input (never throws, always terminates). */
    private static final class Parser {
        private final String input;
        private int pos;

        Parser(String input) {
            this.input = input;
        }

        TypeName parseType() {
            skipSpaces();
            if (peek() == '?') {
                pos++;
                skipSpaces();
                if (input.startsWith("extends", pos)) {
                    pos += "extends".length();
                    return parseType();
                }
                if (input.startsWith("super", pos)) {
                    pos += "super".length();
                    parseType();
                }
                return OBJECT;
            }
            int start = pos;
            // '.' is part of qualified names, but "..." marks varargs.
            while (pos < input.length() && isNameChar(input.charAt(pos)) && !input.startsWith("...", pos)) {
                pos++;
            }
            String name = input.substring(start, pos);
            if (name.isEmpty()) {
                pos = input.length();
                return OBJECT;
            }
            List<TypeName> args = new ArrayList<>();
            skipSpaces();
            if (peek() == '<') {
                pos++;
                do {
                    args.add(parseType());
                } while (consume(','));
                consume('>');
            }
            boolean isArray = false;
            skipSpaces();
            while (input.startsWith("[]", pos) || input.startsWith("...", pos)) {
                pos += input.startsWith("[]", pos) ? 2 : 3;
                isArray = true;
                skipSpaces();
            }
            return new TypeName(name, args, isArray);
        }

        private static boolean isNameChar(char c) {
            return Character.isJavaIdentifierPart(c) || c == '.';
        }

        private char peek() {
            return pos < input.length() ? input.charAt(pos) : '\0';
        }

        private boolean consume(char expected) {
            skipSpaces();
            if (peek() == expected) {
                pos++;
                return true;
            }
            return false;
        }

        private void skipSpaces() {
            while (pos < input.length() && Character.isWhitespace(input.charAt(pos))) {
                pos++;
            }
        }
    }
}
