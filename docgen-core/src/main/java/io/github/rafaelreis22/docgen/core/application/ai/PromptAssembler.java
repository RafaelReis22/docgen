package io.github.rafaelreis22.docgen.core.application.ai;

import io.github.rafaelreis22.docgen.core.domain.BusinessRule;
import io.github.rafaelreis22.docgen.core.domain.CodeUnit;
import io.github.rafaelreis22.docgen.core.domain.Endpoint;
import io.github.rafaelreis22.docgen.core.domain.FieldInfo;
import io.github.rafaelreis22.docgen.core.domain.Layer;
import io.github.rafaelreis22.docgen.core.domain.MethodInfo;
import io.github.rafaelreis22.docgen.core.domain.ParamSource;
import io.github.rafaelreis22.docgen.core.domain.ParameterInfo;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;
import io.github.rafaelreis22.docgen.core.domain.TypeName;
import io.github.rafaelreis22.docgen.core.domain.UnitKind;
import io.github.rafaelreis22.docgen.core.port.LlmRequest;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Builds the three inputs of the "AI Processing" stage:
 * Instruction Set (system prompt, versioned in resources), Contextual Prompt (structure of the element
 * being documented) and Business Rules (documented + detected in code).
 */
public final class PromptAssembler {

    static final int MAX_CONTEXT_CHARS = 12_000;
    static final int MAX_RULES_CHARS = 4_000;
    private static final String TRUNCATED = "\n[... truncated to fit the context budget ...]";

    private final String instructionSet;
    private final String endpointTemplate;
    private final String componentTemplate;
    private final String architectureTemplate;
    private final SecretRedactor redactor;

    public PromptAssembler(String language, SecretRedactor redactor) {
        Objects.requireNonNull(language, "language");
        this.redactor = Objects.requireNonNull(redactor, "redactor");
        this.instructionSet = load("instruction-set.md").replace("{{language}}", language);
        this.endpointTemplate = load("endpoint.md");
        this.componentTemplate = load("component.md");
        this.architectureTemplate = load("architecture.md");
    }

    public LlmRequest endpointPrompt(ProjectModel model, Endpoint endpoint, List<BusinessRule> rules) {
        Set<String> involved = new TreeSet<>();
        involved.add(endpoint.controller());
        model.findUnit(endpoint.controller()).ifPresent(c -> involved.addAll(c.dependencies()));
        return request(endpointTemplate, model.name(), endpointContext(model, endpoint),
                relevantRules(rules, involved));
    }

    public LlmRequest componentPrompt(ProjectModel model, CodeUnit unit, List<BusinessRule> rules) {
        return request(componentTemplate, model.name(), componentContext(model, unit),
                relevantRules(rules, Set.of(unit.simpleName())));
    }

    public LlmRequest architecturePrompt(ProjectModel model, List<BusinessRule> rules) {
        return request(architectureTemplate, model.name(), architectureContext(model), formatRules(rules));
    }

    private LlmRequest request(String template, String project, String context, String rules) {
        String user = template
                .replace("{{project}}", project)
                .replace("{{context}}", truncate(context, MAX_CONTEXT_CHARS))
                .replace("{{rules}}", truncate(rules, MAX_RULES_CHARS));
        return new LlmRequest(instructionSet, redactor.redact(user));
    }

    private String endpointContext(ProjectModel model, Endpoint endpoint) {
        StringBuilder sb = new StringBuilder();
        MethodInfo handler = endpoint.handler();
        sb.append("Endpoint: ").append(endpoint.id()).append('\n');
        sb.append("Handler: ").append(endpoint.controller()).append('#').append(handler.name()).append('\n');
        sb.append("Signature: ").append(handler.signature()).append('\n');
        appendIfPresent(sb, "Javadoc: ", handler.javadoc());
        sb.append("Success status: ").append(endpoint.successStatus()).append('\n');

        List<ParameterInfo> params = handler.parameters().stream()
                .filter(p -> p.source() != ParamSource.OTHER && p.source() != ParamSource.BODY).toList();
        if (!params.isEmpty()) {
            sb.append("Parameters:\n");
            for (ParameterInfo p : params) {
                sb.append("- ").append(p.externalName()).append(" (").append(p.source().name().toLowerCase())
                        .append(", ").append(p.type()).append(p.required() || p.source() == ParamSource.PATH ? ", required" : ", optional")
                        .append(')').append(constraints(p.constraints().stream().map(Object::toString).toList()))
                        .append('\n');
            }
        }
        endpoint.requestBody().ifPresent(body -> {
            sb.append("Request body: ").append(body.type()).append('\n');
            describeType(model, body.type(), sb);
        });
        TypeName response = endpoint.responseType();
        sb.append("Response body: ").append(response.isVoid() ? "none" : response.toString()).append('\n');
        describeType(model, response, sb);

        model.findUnit(endpoint.controller()).ifPresent(controller -> {
            for (String dependency : new TreeSet<>(controller.dependencies())) {
                model.findUnit(dependency).ifPresent(collaborator -> {
                    sb.append("Collaborator ").append(collaborator.simpleName())
                            .append(" (").append(collaborator.layer().displayName()).append(") methods:\n");
                    collaborator.methods().forEach(m -> sb.append("- ").append(m.signature())
                            .append(m.javadoc().isBlank() ? "" : " — " + oneLine(m.javadoc())).append('\n'));
                });
            }
        });
        return sb.toString();
    }

    private String componentContext(ProjectModel model, CodeUnit unit) {
        StringBuilder sb = new StringBuilder();
        sb.append("Component: ").append(unit.simpleName()).append(" (").append(unit.kind().name().toLowerCase())
                .append(", layer: ").append(unit.layer().displayName()).append(")\n");
        sb.append("Package: ").append(unit.packageName()).append('\n');
        appendIfPresent(sb, "Javadoc: ", unit.javadoc());
        if (unit.kind() == UnitKind.ENUM) {
            sb.append("Values: ").append(String.join(", ", unit.enumConstants())).append('\n');
        }
        if (!unit.fields().isEmpty() && (unit.layer().isDataSchema() || unit.layer() == Layer.OTHER)) {
            sb.append("Fields:\n");
            unit.fields().forEach(f -> sb.append(fieldLine(f)));
        }
        if (!unit.methods().isEmpty()) {
            sb.append("Public methods:\n");
            unit.methods().forEach(m -> sb.append("- ").append(m.signature())
                    .append(m.javadoc().isBlank() ? "" : " — " + oneLine(m.javadoc())).append('\n'));
        }
        Set<String> known = unit.dependencies().stream().filter(d -> model.findUnit(d).isPresent())
                .collect(Collectors.toCollection(TreeSet::new));
        if (!known.isEmpty()) {
            sb.append("Depends on: ").append(String.join(", ", known)).append('\n');
        }
        List<String> usedBy = model.units().stream()
                .filter(u -> u.dependencies().contains(unit.simpleName()) && !u.simpleName().equals(unit.simpleName()))
                .map(CodeUnit::simpleName).sorted().toList();
        if (!usedBy.isEmpty()) {
            sb.append("Used by: ").append(String.join(", ", usedBy)).append('\n');
        }
        return sb.toString();
    }

    private String architectureContext(ProjectModel model) {
        StringBuilder sb = new StringBuilder();
        for (Layer layer : Layer.values()) {
            List<CodeUnit> units = model.unitsIn(layer);
            if (!units.isEmpty()) {
                sb.append(layer.displayName()).append(": ")
                        .append(units.stream().map(CodeUnit::simpleName).collect(Collectors.joining(", "))).append('\n');
            }
        }
        sb.append("Dependencies:\n");
        for (CodeUnit unit : model.units()) {
            Set<String> known = unit.dependencies().stream().filter(d -> model.findUnit(d).isPresent())
                    .collect(Collectors.toCollection(TreeSet::new));
            if (!known.isEmpty()) {
                sb.append("- ").append(unit.simpleName()).append(" -> ").append(String.join(", ", known)).append('\n');
            }
        }
        sb.append("Endpoints (").append(model.endpoints().size()).append("):\n");
        model.endpoints().forEach(e -> sb.append("- ").append(e.id()).append(" -> ")
                .append(e.controller()).append('#').append(e.handler().name()).append('\n'));
        return sb.toString();
    }

    private static void describeType(ProjectModel model, TypeName type, StringBuilder sb) {
        Set<String> visited = new TreeSet<>();
        describeTypeRecursive(model, type, sb, visited, 0);
    }

    private static void describeTypeRecursive(ProjectModel model, TypeName type, StringBuilder sb,
                                              Set<String> visited, int depth) {
        if (depth > 2) {
            return;
        }
        for (TypeName argument : type.arguments()) {
            describeTypeRecursive(model, argument, sb, visited, depth);
        }
        model.findUnit(type.simpleName()).ifPresent(unit -> {
            if (!visited.add(unit.simpleName())) {
                return;
            }
            String indent = "  ".repeat(depth + 1);
            if (unit.kind() == UnitKind.ENUM) {
                sb.append(indent).append(unit.simpleName()).append(" values: ")
                        .append(String.join(", ", unit.enumConstants())).append('\n');
                return;
            }
            sb.append(indent).append(unit.simpleName()).append(" fields:\n");
            for (FieldInfo field : unit.fields()) {
                sb.append(indent).append(fieldLine(field));
                describeTypeRecursive(model, field.type(), sb, visited, depth + 1);
            }
        });
    }

    private static String fieldLine(FieldInfo f) {
        return "- " + f.name() + ": " + f.type() + (f.required() ? " (required)" : "")
                + constraints(f.constraints().stream().map(Object::toString).toList())
                + (f.javadoc().isBlank() ? "" : " — " + oneLine(f.javadoc())) + "\n";
    }

    private static String relevantRules(List<BusinessRule> rules, Set<String> units) {
        List<BusinessRule> relevant = rules.stream()
                .filter(r -> r.origin() == BusinessRule.Origin.DOCUMENT
                        || units.stream().anyMatch(r::belongsTo))
                .toList();
        return formatRules(relevant);
    }

    private static String formatRules(List<BusinessRule> rules) {
        if (rules.isEmpty()) {
            return "(none)";
        }
        return rules.stream()
                .map(r -> "- [" + (r.origin() == BusinessRule.Origin.CODE ? "code: " + r.location() : "documented")
                        + "] " + r.text())
                .collect(Collectors.joining("\n"));
    }

    private static String constraints(List<String> constraints) {
        return constraints.isEmpty() ? "" : " " + String.join(" ", constraints);
    }

    private static void appendIfPresent(StringBuilder sb, String label, String value) {
        if (value != null && !value.isBlank()) {
            sb.append(label).append(oneLine(value)).append('\n');
        }
    }

    private static String oneLine(String text) {
        return text.replaceAll("\\s+", " ").strip();
    }

    static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max) + TRUNCATED;
    }

    private static String load(String name) {
        String path = "/docgen/prompts/" + name;
        try (InputStream in = PromptAssembler.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing prompt resource " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read prompt resource " + path, e);
        }
    }
}
