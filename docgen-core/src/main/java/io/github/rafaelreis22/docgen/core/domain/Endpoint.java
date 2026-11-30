package io.github.rafaelreis22.docgen.core.domain;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * An HTTP operation exposed by a controller.
 *
 * @param responseType  the payload type after unwrapping {@code ResponseEntity}/{@code Optional}
 * @param successStatus status declared with {@code @ResponseStatus}, otherwise Spring's default (200)
 */
public record Endpoint(HttpMethod method,
                       String path,
                       String controller,
                       MethodInfo handler,
                       TypeName responseType,
                       int successStatus) {

    public Endpoint {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(controller, "controller");
        Objects.requireNonNull(handler, "handler");
        Objects.requireNonNull(responseType, "responseType");
    }

    /** Stable identifier, e.g. {@code GET /api/orders/{id}}. */
    public String id() {
        return method + " " + path;
    }

    public Optional<ParameterInfo> requestBody() {
        return handler.parameters().stream().filter(p -> p.source() == ParamSource.BODY).findFirst();
    }

    public List<ParameterInfo> parameters(ParamSource source) {
        return handler.parameters().stream().filter(p -> p.source() == source).toList();
    }
}
