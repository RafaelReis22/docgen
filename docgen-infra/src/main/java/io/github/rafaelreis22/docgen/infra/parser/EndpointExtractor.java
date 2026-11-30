package io.github.rafaelreis22.docgen.infra.parser;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ModifiersTree;
import io.github.rafaelreis22.docgen.core.domain.Endpoint;
import io.github.rafaelreis22.docgen.core.domain.HttpMethod;
import io.github.rafaelreis22.docgen.core.domain.MethodInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Spring MVC mapping annotations to {@link Endpoint}s. */
final class EndpointExtractor {

    private static final Map<String, HttpMethod> SHORTCUTS = Map.of(
            "GetMapping", HttpMethod.GET,
            "PostMapping", HttpMethod.POST,
            "PutMapping", HttpMethod.PUT,
            "PatchMapping", HttpMethod.PATCH,
            "DeleteMapping", HttpMethod.DELETE);

    private static final Map<String, Integer> STATUS_CODES = Map.ofEntries(
            Map.entry("OK", 200), Map.entry("CREATED", 201), Map.entry("ACCEPTED", 202),
            Map.entry("NON_AUTHORITATIVE_INFORMATION", 203), Map.entry("NO_CONTENT", 204),
            Map.entry("RESET_CONTENT", 205), Map.entry("PARTIAL_CONTENT", 206));

    private static final String[] PATH_KEYS = {"value", "path"};

    private EndpointExtractor() {
    }

    /** Base paths declared by a class-level {@code @RequestMapping}; {@code [""]} when absent. */
    static List<String> basePaths(ModifiersTree classModifiers) {
        return Annotations.find(classModifiers, "RequestMapping")
                .map(a -> Annotations.all(a, PATH_KEYS))
                .filter(paths -> !paths.isEmpty())
                .orElse(List.of(""));
    }

    static List<Endpoint> extract(String controller, List<String> basePaths, ModifiersTree methodModifiers,
                                  MethodInfo handler) {
        List<Endpoint> endpoints = new ArrayList<>();
        for (AnnotationTree annotation : methodModifiers.getAnnotations()) {
            String name = Annotations.simpleName(annotation);
            List<HttpMethod> methods;
            if (SHORTCUTS.containsKey(name)) {
                methods = List.of(SHORTCUTS.get(name));
            } else if ("RequestMapping".equals(name)) {
                methods = Annotations.all(annotation, "method").stream()
                        .map(EndpointExtractor::httpMethod).flatMap(Optional::stream).toList();
                if (methods.isEmpty()) {
                    // Unrestricted mappings accept any verb; GET is documented as the canonical one.
                    methods = List.of(HttpMethod.GET);
                }
            } else {
                continue;
            }
            List<String> subPaths = Annotations.all(annotation, PATH_KEYS);
            if (subPaths.isEmpty()) {
                subPaths = List.of("");
            }
            int status = successStatus(methodModifiers);
            for (String base : basePaths) {
                for (String sub : subPaths) {
                    for (HttpMethod method : methods) {
                        endpoints.add(new Endpoint(method, joinPaths(base, sub), controller, handler,
                                handler.returnType(), status));
                    }
                }
            }
        }
        return endpoints;
    }

    static int successStatus(ModifiersTree methodModifiers) {
        return Annotations.find(methodModifiers, "ResponseStatus")
                .flatMap(a -> Annotations.first(a, "value", "code"))
                .map(code -> STATUS_CODES.getOrDefault(code, 200))
                .orElse(200);
    }

    /** Joins and normalises paths; drops regex constraints from template variables ({id:\d+} → {id}). */
    static String joinPaths(String base, String sub) {
        String joined = ("/" + base + "/" + sub).replaceAll("/+", "/");
        joined = joined.replaceAll("\\{([^}:]+):[^}]*}", "{$1}");
        if (joined.length() > 1 && joined.endsWith("/")) {
            joined = joined.substring(0, joined.length() - 1);
        }
        return joined;
    }

    private static Optional<HttpMethod> httpMethod(String name) {
        try {
            return Optional.of(HttpMethod.valueOf(name));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
