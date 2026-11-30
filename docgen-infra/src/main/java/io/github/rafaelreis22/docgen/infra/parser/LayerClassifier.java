package io.github.rafaelreis22.docgen.infra.parser;

import io.github.rafaelreis22.docgen.core.domain.Layer;
import io.github.rafaelreis22.docgen.core.domain.UnitKind;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Assigns a type to one of the application layers of the diagram (Controllers, DTOs, Services,
 * Entities/Models) plus Repositories. Precedence: stereotype annotation, repository supertype,
 * DTO naming convention, package naming convention, records as DTOs.
 */
final class LayerClassifier {

    private static final Set<String> CONTROLLER_ANNOTATIONS = Set.of("RestController", "Controller");
    private static final Set<String> SERVICE_ANNOTATIONS = Set.of("Service");
    private static final Set<String> REPOSITORY_ANNOTATIONS = Set.of("Repository");
    private static final Set<String> ENTITY_ANNOTATIONS = Set.of("Entity", "Document", "Table", "Embeddable", "MappedSuperclass");
    private static final List<String> DTO_SUFFIXES = List.of("Dto", "DTO", "Request", "Response", "Payload");
    private static final Set<String> REPOSITORY_SUPERTYPES = Set.of("Repository", "CrudRepository", "JpaRepository",
            "PagingAndSortingRepository", "ListCrudRepository", "MongoRepository", "ReactiveCrudRepository");

    private static final Set<String> SERVICE_PACKAGES = Set.of("service", "services", "usecase", "usecases");
    private static final Set<String> REPOSITORY_PACKAGES = Set.of("repository", "repositories", "dao", "persistence");
    private static final Set<String> ENTITY_PACKAGES = Set.of("entity", "entities", "model", "models", "domain");
    private static final Set<String> DTO_PACKAGES = Set.of("dto", "dtos", "payload", "payloads", "request", "response");

    private LayerClassifier() {
    }

    static Layer classify(String simpleName, String packageName, UnitKind kind,
                          Collection<String> annotations, Collection<String> supertypes) {
        if (annotations.stream().anyMatch(CONTROLLER_ANNOTATIONS::contains)) {
            return Layer.CONTROLLER;
        }
        if (annotations.stream().anyMatch(SERVICE_ANNOTATIONS::contains)) {
            return Layer.SERVICE;
        }
        if (annotations.stream().anyMatch(REPOSITORY_ANNOTATIONS::contains)
                || (kind == UnitKind.INTERFACE && supertypes.stream().anyMatch(REPOSITORY_SUPERTYPES::contains))) {
            return Layer.REPOSITORY;
        }
        if (annotations.stream().anyMatch(ENTITY_ANNOTATIONS::contains)) {
            return Layer.ENTITY;
        }
        if (kind != UnitKind.ENUM && DTO_SUFFIXES.stream().anyMatch(simpleName::endsWith)) {
            return Layer.DTO;
        }
        List<String> segments = Arrays.asList(packageName.split("\\."));
        if (segments.stream().anyMatch(DTO_PACKAGES::contains)) {
            return Layer.DTO;
        }
        if (segments.stream().anyMatch(ENTITY_PACKAGES::contains)) {
            return Layer.ENTITY;
        }
        if (segments.stream().anyMatch(SERVICE_PACKAGES::contains) && kind != UnitKind.RECORD && kind != UnitKind.ENUM) {
            return Layer.SERVICE;
        }
        if (segments.stream().anyMatch(REPOSITORY_PACKAGES::contains) && kind == UnitKind.INTERFACE) {
            return Layer.REPOSITORY;
        }
        if (kind == UnitKind.RECORD) {
            return Layer.DTO;
        }
        return Layer.OTHER;
    }
}
