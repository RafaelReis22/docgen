package io.github.rafaelreis22.docgen.core.domain;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A top-level type found in the analysed project.
 *
 * @param dependencies simple names of types this unit depends on (fields / constructor parameters)
 * @param contentHash  SHA-256 of the source file; used to cache AI output per unchanged file
 */
public record CodeUnit(String qualifiedName,
                       String simpleName,
                       String packageName,
                       UnitKind kind,
                       Layer layer,
                       String javadoc,
                       List<FieldInfo> fields,
                       List<MethodInfo> methods,
                       List<String> enumConstants,
                       Set<String> dependencies,
                       String sourceFile,
                       String contentHash) {

    public CodeUnit {
        Objects.requireNonNull(qualifiedName, "qualifiedName");
        Objects.requireNonNull(simpleName, "simpleName");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(layer, "layer");
        packageName = packageName == null ? "" : packageName;
        javadoc = javadoc == null ? "" : javadoc;
        fields = List.copyOf(fields);
        methods = List.copyOf(methods);
        enumConstants = List.copyOf(enumConstants);
        dependencies = Set.copyOf(dependencies);
        sourceFile = sourceFile == null ? "" : sourceFile;
        contentHash = contentHash == null ? "" : contentHash;
    }
}
