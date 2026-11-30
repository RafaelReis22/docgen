package io.github.rafaelreis22.docgen.infra.parser;

import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IfTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.ThrowTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreeScanner;
import io.github.rafaelreis22.docgen.core.domain.BusinessRule;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Detects business rules encoded as guarded exceptions, e.g.
 * {@code if (order.getStatus() == SHIPPED) throw new BusinessException("...")} or
 * {@code repository.findById(id).orElseThrow(() -> new NotFoundException("..."))}.
 */
final class RuleExtractor extends TreeScanner<Void, Void> {

    private static final int MAX_EXPRESSION_LENGTH = 140;

    private final String location;
    private final List<BusinessRule> sink;
    private final Deque<String> conditions = new ArrayDeque<>();

    RuleExtractor(String unitName, String methodName, List<BusinessRule> sink) {
        this.location = unitName + "." + methodName;
        this.sink = sink;
    }

    @Override
    public Void visitIf(IfTree tree, Void unused) {
        scan(tree.getCondition(), null);
        String condition = describe(tree.getCondition());
        conditions.push(condition);
        scan(tree.getThenStatement(), null);
        conditions.pop();
        if (tree.getElseStatement() != null) {
            conditions.push("not (" + condition + ")");
            scan(tree.getElseStatement(), null);
            conditions.pop();
        }
        return null;
    }

    @Override
    public Void visitThrow(ThrowTree tree, Void unused) {
        if (tree.getExpression() instanceof NewClassTree exception) {
            String condition = conditions.peek();
            record(exception, condition == null ? null : "`" + condition + "`");
        }
        return super.visitThrow(tree, unused);
    }

    @Override
    public Void visitMethodInvocation(MethodInvocationTree tree, Void unused) {
        if (tree.getMethodSelect() instanceof MemberSelectTree select
                && "orElseThrow".contentEquals(select.getIdentifier())
                && tree.getArguments().size() == 1
                && tree.getArguments().getFirst() instanceof LambdaExpressionTree lambda
                && lambda.getBody() instanceof NewClassTree exception) {
            record(exception, "`" + describe(select.getExpression()) + "` finds nothing");
            // Do not descend into the lambda again: the exception is already recorded.
            scan(select.getExpression(), null);
            return null;
        }
        return super.visitMethodInvocation(tree, unused);
    }

    /** @param whenClause already formatted (Markdown) condition, or null when the throw is unconditional */
    private void record(NewClassTree exception, String whenClause) {
        String type = exception.getIdentifier().toString();
        type = type.substring(type.lastIndexOf('.') + 1);
        StringBuilder text = new StringBuilder("Throws `").append(type).append('`');
        if (!exception.getArguments().isEmpty() && exception.getArguments().getFirst() instanceof LiteralTree literal
                && literal.getValue() instanceof String message) {
            text.append(" (\"").append(message).append("\")");
        }
        if (whenClause != null && !whenClause.isBlank()) {
            text.append(" when ").append(whenClause);
        }
        sink.add(new BusinessRule(BusinessRule.Origin.CODE, location, text.toString()));
    }

    private static String describe(ExpressionTree expression) {
        Tree current = expression;
        while (current instanceof ParenthesizedTree parenthesized) {
            current = parenthesized.getExpression();
        }
        String text = current.toString().replaceAll("\\s+", " ").strip();
        return text.length() <= MAX_EXPRESSION_LENGTH ? text : text.substring(0, MAX_EXPRESSION_LENGTH) + "…";
    }
}
