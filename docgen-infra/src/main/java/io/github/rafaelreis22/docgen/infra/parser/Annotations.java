package io.github.rafaelreis22.docgen.infra.parser;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.Tree;
import io.github.rafaelreis22.docgen.core.domain.Constraint;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Reads annotations from the javac syntax tree without resolving symbols. */
final class Annotations {

    static final Set<String> CONSTRAINTS = Set.of(
            "NotNull", "NotBlank", "NotEmpty", "Size", "Length", "Min", "Max", "DecimalMin", "DecimalMax",
            "Positive", "PositiveOrZero", "Negative", "NegativeOrZero", "Email", "Pattern",
            "Past", "PastOrPresent", "Future", "FutureOrPresent");

    private static final Set<String> NON_SCHEMA_ATTRIBUTES = Set.of("message", "groups", "payload");

    private Annotations() {
    }

    static String simpleName(AnnotationTree annotation) {
        String full = annotation.getAnnotationType().toString();
        return full.substring(full.lastIndexOf('.') + 1);
    }

    static Set<String> names(ModifiersTree modifiers) {
        Set<String> names = new LinkedHashSet<>();
        modifiers.getAnnotations().forEach(a -> names.add(simpleName(a)));
        return names;
    }

    static Optional<AnnotationTree> find(ModifiersTree modifiers, String... simpleNames) {
        Set<String> wanted = Set.of(simpleNames);
        for (AnnotationTree annotation : modifiers.getAnnotations()) {
            if (wanted.contains(simpleName(annotation))) {
                return Optional.of(annotation);
            }
        }
        return Optional.empty();
    }

    /** Attribute values by name; an unnamed argument is reported as {@code value}. */
    static Map<String, List<String>> attributes(AnnotationTree annotation) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (ExpressionTree argument : annotation.getArguments()) {
            if (argument instanceof AssignmentTree assignment) {
                result.put(assignment.getVariable().toString(), values(assignment.getExpression()));
            } else {
                result.put("value", values(argument));
            }
        }
        return result;
    }

    static Optional<String> first(AnnotationTree annotation, String... keys) {
        List<String> values = all(annotation, keys);
        return values.isEmpty() ? Optional.empty() : Optional.of(values.getFirst());
    }

    static List<String> all(AnnotationTree annotation, String... keys) {
        Map<String, List<String>> attributes = attributes(annotation);
        for (String key : keys) {
            List<String> values = attributes.get(key);
            if (values != null && !values.isEmpty()) {
                return values;
            }
        }
        return List.of();
    }

    static List<Constraint> constraints(ModifiersTree modifiers) {
        List<Constraint> constraints = new ArrayList<>();
        for (AnnotationTree annotation : modifiers.getAnnotations()) {
            String name = simpleName(annotation);
            if (CONSTRAINTS.contains(name)) {
                Map<String, String> attrs = new LinkedHashMap<>();
                attributes(annotation).forEach((key, values) -> {
                    if (!values.isEmpty() && !NON_SCHEMA_ATTRIBUTES.contains(key)) {
                        attrs.put(key, values.getFirst());
                    }
                });
                constraints.add(new Constraint(name, attrs));
            }
        }
        return constraints;
    }

    private static List<String> values(ExpressionTree expression) {
        List<String> values = new ArrayList<>();
        if (expression instanceof NewArrayTree array) {
            if (array.getInitializers() != null) {
                array.getInitializers().forEach(e -> values.addAll(values(e)));
            }
        } else {
            values.add(value(expression));
        }
        return values;
    }

    private static String value(ExpressionTree expression) {
        if (expression instanceof LiteralTree literal) {
            return String.valueOf(literal.getValue());
        }
        if (expression instanceof MemberSelectTree select) {
            return select.getIdentifier().toString();
        }
        if (expression instanceof IdentifierTree identifier) {
            return identifier.getName().toString();
        }
        if (expression instanceof BinaryTree binary && isLiteralConcatenation(binary)) {
            return value(binary.getLeftOperand()) + value(binary.getRightOperand());
        }
        // Unresolvable without symbol resolution (e.g. a constant + literal): keep the source text.
        return expression.toString();
    }

    private static boolean isLiteralConcatenation(ExpressionTree tree) {
        if (tree instanceof LiteralTree) {
            return true;
        }
        return tree instanceof BinaryTree binary && binary.getKind() == Tree.Kind.PLUS
                && isLiteralConcatenation(binary.getLeftOperand())
                && isLiteralConcatenation(binary.getRightOperand());
    }
}
