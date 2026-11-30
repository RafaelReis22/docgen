package io.github.rafaelreis22.docgen.core.render;

import io.github.rafaelreis22.docgen.core.domain.CodeUnit;
import io.github.rafaelreis22.docgen.core.domain.Constraint;
import io.github.rafaelreis22.docgen.core.domain.DocumentationTexts;
import io.github.rafaelreis22.docgen.core.domain.FieldInfo;
import io.github.rafaelreis22.docgen.core.domain.Layer;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;
import io.github.rafaelreis22.docgen.core.domain.TypeName;
import io.github.rafaelreis22.docgen.core.domain.UnitKind;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Maps Java types to JSON Schema (OpenAPI 3.1 dialect). Project types become {@code $ref}s and are
 * collected so that only schemas reachable from the API surface are emitted.
 * Not thread-safe: create one instance per rendering.
 */
final class SchemaMapper {

    static final String REF_PREFIX = "#/components/schemas/";

    private static final Set<String> UNWRAP = Set.of("Optional", "ResponseEntity", "CompletableFuture", "HttpEntity");
    private static final Set<String> COLLECTIONS = Set.of("List", "Set", "Collection", "Iterable", "SortedSet",
            "LinkedList", "ArrayList", "HashSet", "TreeSet", "Stream", "Page", "Slice");
    private static final Set<String> MAPS = Set.of("Map", "HashMap", "LinkedHashMap", "TreeMap", "SortedMap");
    private static final Set<Layer> NON_SCHEMA_LAYERS = Set.of(Layer.CONTROLLER, Layer.SERVICE, Layer.REPOSITORY);

    private final ProjectModel model;
    private final Map<String, CodeUnit> referenced = new TreeMap<>();

    SchemaMapper(ProjectModel model) {
        this.model = model;
    }

    /** Removes transport wrappers such as {@code ResponseEntity<T>} and {@code Optional<T>}. */
    static TypeName unwrap(TypeName type) {
        TypeName current = type;
        while (!current.array() && UNWRAP.contains(current.simpleName())) {
            current = current.firstArgumentOr(TypeName.OBJECT);
        }
        return current;
    }

    Map<String, Object> schemaFor(TypeName raw) {
        TypeName type = unwrap(raw);
        if (type.array() && !"byte".equals(type.name())) {
            TypeName element = new TypeName(type.name(), type.arguments(), false);
            return mapOf("type", "array", "items", schemaFor(element));
        }
        String name = type.simpleName();
        if (COLLECTIONS.contains(name)) {
            return mapOf("type", "array", "items", schemaFor(type.firstArgumentOr(TypeName.OBJECT)));
        }
        if (MAPS.contains(name)) {
            TypeName valueType = type.arguments().size() == 2 ? type.arguments().get(1) : TypeName.OBJECT;
            return mapOf("type", "object", "additionalProperties", schemaFor(valueType));
        }
        Optional<Map<String, Object>> scalar = scalar(type);
        if (scalar.isPresent()) {
            return scalar.get();
        }
        Optional<CodeUnit> unit = model.findUnit(name).filter(SchemaMapper::isSchemaUnit);
        if (unit.isPresent()) {
            referenced.putIfAbsent(name, unit.get());
            return mapOf("$ref", REF_PREFIX + name);
        }
        return mapOf("type", "object");
    }

    /** Human-readable type label for Markdown tables. */
    static String label(TypeName type) {
        return unwrap(type).toString();
    }

    static boolean isSchemaUnit(CodeUnit unit) {
        return unit.kind() == UnitKind.ENUM || !NON_SCHEMA_LAYERS.contains(unit.layer());
    }

    /** Builds component schemas for every referenced unit, following references transitively. */
    Map<String, Object> components(DocumentationTexts texts) {
        Map<String, Object> schemas = new TreeMap<>();
        boolean grew = true;
        while (grew) {
            grew = false;
            for (CodeUnit unit : List.copyOf(referenced.values())) {
                if (!schemas.containsKey(unit.simpleName())) {
                    schemas.put(unit.simpleName(), unitSchema(unit, texts));
                    grew = true;
                }
            }
        }
        return schemas;
    }

    private Map<String, Object> unitSchema(CodeUnit unit, DocumentationTexts texts) {
        Map<String, Object> schema = new LinkedHashMap<>();
        String description = firstNonBlank(texts.componentOf(unit), unit.javadoc());
        if (unit.kind() == UnitKind.ENUM) {
            schema.put("type", "string");
            schema.put("enum", unit.enumConstants());
        } else {
            schema.put("type", "object");
            Map<String, Object> properties = new LinkedHashMap<>();
            List<String> required = new ArrayList<>();
            for (FieldInfo field : unit.fields()) {
                Map<String, Object> property = new LinkedHashMap<>(schemaFor(field.type()));
                applyConstraints(property, field.constraints());
                if (!field.javadoc().isBlank()) {
                    property.put("description", field.javadoc());
                }
                properties.put(field.name(), property);
                if (field.required()) {
                    required.add(field.name());
                }
            }
            schema.put("properties", properties);
            if (!required.isEmpty()) {
                schema.put("required", required);
            }
        }
        if (!description.isBlank()) {
            schema.put("description", description);
        }
        return schema;
    }

    static void applyConstraints(Map<String, Object> schema, List<Constraint> constraints) {
        if (schema.containsKey("$ref")) {
            return;
        }
        boolean isArray = "array".equals(schema.get("type"));
        for (Constraint c : constraints) {
            switch (c.name()) {
                case "Size", "Length" -> {
                    c.attribute("min").flatMap(SchemaMapper::number)
                            .ifPresent(n -> schema.put(isArray ? "minItems" : "minLength", n));
                    c.attribute("max").flatMap(SchemaMapper::number)
                            .ifPresent(n -> schema.put(isArray ? "maxItems" : "maxLength", n));
                }
                case "NotBlank", "NotEmpty" -> schema.putIfAbsent(isArray ? "minItems" : "minLength", 1);
                case "Min", "DecimalMin" -> valueOf(c).ifPresent(n -> schema.put("minimum", n));
                case "Max", "DecimalMax" -> valueOf(c).ifPresent(n -> schema.put("maximum", n));
                case "Positive" -> schema.put("exclusiveMinimum", 0);
                case "PositiveOrZero" -> schema.put("minimum", 0);
                case "Negative" -> schema.put("exclusiveMaximum", 0);
                case "NegativeOrZero" -> schema.put("maximum", 0);
                case "Email" -> schema.put("format", "email");
                case "Pattern" -> c.attribute("regexp").ifPresent(p -> schema.put("pattern", p));
                case "Past", "PastOrPresent", "Future", "FutureOrPresent" -> appendDescription(schema, "Must be " + humanize(c.name()) + ".");
                default -> { /* constraint without a JSON Schema equivalent */ }
            }
        }
    }

    private static Optional<Number> valueOf(Constraint c) {
        return c.attribute("value").flatMap(SchemaMapper::number);
    }

    static Optional<Number> number(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String s = raw.trim().replaceAll("[lLdDfF]$", "").replace("_", "");
        try {
            return Optional.of(Long.parseLong(s));
        } catch (NumberFormatException notLong) {
            try {
                return Optional.of(Double.parseDouble(s));
            } catch (NumberFormatException notDouble) {
                return Optional.empty();
            }
        }
    }

    private static Optional<Map<String, Object>> scalar(TypeName type) {
        if (type.array() && "byte".equals(type.name())) {
            return Optional.of(mapOf("type", "string", "format", "byte"));
        }
        return Optional.ofNullable(switch (type.simpleName()) {
            case "String", "CharSequence", "char", "Character" -> mapOf("type", "string");
            case "int", "Integer", "short", "Short", "byte", "Byte" -> mapOf("type", "integer", "format", "int32");
            case "long", "Long", "BigInteger" -> mapOf("type", "integer", "format", "int64");
            case "float", "Float" -> mapOf("type", "number", "format", "float");
            case "double", "Double" -> mapOf("type", "number", "format", "double");
            case "BigDecimal", "Number" -> mapOf("type", "number");
            case "boolean", "Boolean" -> mapOf("type", "boolean");
            case "UUID" -> mapOf("type", "string", "format", "uuid");
            case "LocalDate" -> mapOf("type", "string", "format", "date");
            case "LocalDateTime", "OffsetDateTime", "ZonedDateTime", "Instant", "Date", "Timestamp" ->
                    mapOf("type", "string", "format", "date-time");
            case "LocalTime", "OffsetTime" -> mapOf("type", "string", "format", "time");
            case "Duration" -> mapOf("type", "string", "format", "duration");
            case "URI", "URL" -> mapOf("type", "string", "format", "uri");
            case "MultipartFile", "Resource", "InputStream" -> mapOf("type", "string", "format", "binary");
            case "Object", "JsonNode" -> mapOf("type", "object");
            default -> null;
        });
    }

    private static void appendDescription(Map<String, Object> schema, String text) {
        Object existing = schema.get("description");
        schema.put("description", existing == null ? text : existing + " " + text);
    }

    private static String humanize(String camel) {
        return camel.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase();
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : (b == null ? "" : b);
    }

    static Map<String, Object> mapOf(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}
