package io.github.rafaelreis22.docgen.core;

import io.github.rafaelreis22.docgen.core.domain.BusinessRule;
import io.github.rafaelreis22.docgen.core.domain.CodeUnit;
import io.github.rafaelreis22.docgen.core.domain.Constraint;
import io.github.rafaelreis22.docgen.core.domain.Endpoint;
import io.github.rafaelreis22.docgen.core.domain.FieldInfo;
import io.github.rafaelreis22.docgen.core.domain.HttpMethod;
import io.github.rafaelreis22.docgen.core.domain.Layer;
import io.github.rafaelreis22.docgen.core.domain.MethodInfo;
import io.github.rafaelreis22.docgen.core.domain.ParamSource;
import io.github.rafaelreis22.docgen.core.domain.ParameterInfo;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;
import io.github.rafaelreis22.docgen.core.domain.TypeName;
import io.github.rafaelreis22.docgen.core.domain.UnitKind;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Hand-built model shared by core tests, independent of the parser. */
public final class TestModels {

    private TestModels() {
    }

    public static ProjectModel shop() {
        MethodInfo create = new MethodInfo("create", TypeName.parse("ResponseEntity<ItemDto>"),
                List.of(new ParameterInfo("body", TypeName.parse("CreateItem"), ParamSource.BODY, null, true, List.of()),
                        new ParameterInfo("tenant", TypeName.parse("String"), ParamSource.HEADER, "X-Tenant", true, List.of())),
                "Creates an item. Fails when the SKU already exists.", List.of("PostMapping"));
        MethodInfo get = new MethodInfo("get", TypeName.parse("ItemDto"),
                List.of(new ParameterInfo("itemId", TypeName.parse("long"), ParamSource.PATH, "id", true,
                        List.of(Constraint.of("Positive")))),
                "", List.of("GetMapping"));
        MethodInfo search = new MethodInfo("search", TypeName.parse("List<ItemDto>"),
                List.of(new ParameterInfo("q", TypeName.parse("String"), ParamSource.QUERY, null, false,
                                List.of(new Constraint("Size", Map.of("max", "40")))),
                        new ParameterInfo("principal", TypeName.parse("Principal"), ParamSource.OTHER, null, false, List.of())),
                "", List.of("GetMapping"));
        MethodInfo remove = new MethodInfo("remove", TypeName.VOID, List.of(), "", List.of("DeleteMapping"));

        CodeUnit controller = unit("ItemController", Layer.CONTROLLER, UnitKind.CLASS, List.of(),
                List.of(create, get, search, remove), Set.of("ItemService"));
        CodeUnit service = unit("ItemService", Layer.SERVICE, UnitKind.CLASS, List.of(),
                List.of(new MethodInfo("create", TypeName.parse("ItemDto"), List.of(), "Persists a new item.", List.of())),
                Set.of("ItemRepository"));
        CodeUnit repository = unit("ItemRepository", Layer.REPOSITORY, UnitKind.INTERFACE, List.of(), List.of(), Set.of());
        CodeUnit createItem = unit("CreateItem", Layer.DTO, UnitKind.RECORD, List.of(
                new FieldInfo("sku", TypeName.parse("String"), List.of(Constraint.of("NotBlank"),
                        new Constraint("Pattern", Map.of("regexp", "^[A-Z]+$"))), "Stock keeping unit"),
                new FieldInfo("price", TypeName.parse("BigDecimal"), List.of(Constraint.of("NotNull"),
                        new Constraint("DecimalMin", Map.of("value", "0.01"))), ""),
                new FieldInfo("tags", TypeName.parse("Set<String>"), List.of(new Constraint("Size", Map.of("max", "5"))), "")),
                List.of(), Set.of());
        CodeUnit itemDto = unit("ItemDto", Layer.DTO, UnitKind.RECORD, List.of(
                new FieldInfo("id", TypeName.parse("Long"), List.of(), ""),
                new FieldInfo("status", TypeName.parse("ItemStatus"), List.of(), ""),
                new FieldInfo("attributes", TypeName.parse("Map<String, Integer>"), List.of(), "")),
                List.of(), Set.of("ItemStatus"));
        CodeUnit status = new CodeUnit("shop.ItemStatus", "ItemStatus", "shop", UnitKind.ENUM, Layer.ENTITY, "",
                List.of(), List.of(), List.of("ACTIVE", "RETIRED"), Set.of(), "ItemStatus.java", "h");

        List<Endpoint> endpoints = List.of(
                new Endpoint(HttpMethod.POST, "/items", "ItemController", create, create.returnType(), 201),
                new Endpoint(HttpMethod.GET, "/items/{id}", "ItemController", get, get.returnType(), 200),
                new Endpoint(HttpMethod.GET, "/items", "ItemController", search, search.returnType(), 200),
                new Endpoint(HttpMethod.DELETE, "/items/{id}/{version}", "ItemController", remove, remove.returnType(), 204));

        List<BusinessRule> rules = List.of(new BusinessRule(BusinessRule.Origin.CODE, "ItemService.create",
                "Throws `DuplicateSku` when `exists`"));
        return new ProjectModel("shop", List.of(controller, service, repository, createItem, itemDto, status), endpoints, rules);
    }

    public static CodeUnit unit(String name, Layer layer, UnitKind kind, List<FieldInfo> fields,
                                List<MethodInfo> methods, Set<String> dependencies) {
        return new CodeUnit("shop." + name, name, "shop", kind, layer, "", fields, methods, List.of(),
                dependencies, name + ".java", "hash-" + name);
    }
}
