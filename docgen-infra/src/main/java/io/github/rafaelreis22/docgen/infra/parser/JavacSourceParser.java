package io.github.rafaelreis22.docgen.infra.parser;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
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
import io.github.rafaelreis22.docgen.core.port.CodeParserPort;

import javax.lang.model.element.Modifier;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Static Analysis Engine built on the JDK's own compiler front-end ({@code com.sun.source} Tree API).
 * Parses only — no classpath, no symbol resolution — so it works on any checkout, supports every
 * syntax the running JDK supports and never executes project code (annotation processing is off).
 */
public final class JavacSourceParser implements CodeParserPort {

    static final long MAX_FILE_BYTES = 1_000_000;
    static final int DEFAULT_MAX_FILES = 10_000;
    private static final int BATCH_SIZE = 500;
    private static final Set<String> SKIPPED_DIRECTORIES = Set.of(
            "target", "build", "out", "node_modules", "generated", "generated-sources");
    private static final Set<String> SCALAR_TYPES = Set.of(
            "String", "int", "Integer", "long", "Long", "short", "Short", "byte", "Byte", "double", "Double",
            "float", "Float", "boolean", "Boolean", "char", "Character", "BigDecimal", "BigInteger", "UUID",
            "LocalDate", "LocalDateTime", "OffsetDateTime", "Instant", "ZonedDateTime");

    private final int maxFiles;

    public JavacSourceParser() {
        this(DEFAULT_MAX_FILES);
    }

    public JavacSourceParser(int maxFiles) {
        if (maxFiles <= 0) {
            throw new IllegalArgumentException("maxFiles must be positive");
        }
        this.maxFiles = maxFiles;
    }

    @Override
    public ProjectModel parse(Path sourceRoot, String projectName) {
        Path root = sourceRoot.toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) {
            throw new IllegalArgumentException("Source root is not a directory: " + sourceRoot);
        }
        List<Path> files = collectSources(root);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException("A JDK is required (javax.tools compiler not found); a JRE is not enough");
        }
        Collector collector = new Collector(root);
        try (StandardJavaFileManager fileManager =
                     compiler.getStandardFileManager(d -> { }, Locale.ROOT, StandardCharsets.UTF_8)) {
            for (int from = 0; from < files.size(); from += BATCH_SIZE) {
                List<Path> batch = files.subList(from, Math.min(from + BATCH_SIZE, files.size()));
                Iterable<? extends JavaFileObject> sources = fileManager.getJavaFileObjectsFromPaths(batch);
                JavacTask task = (JavacTask) compiler.getTask(Writer.nullWriter(), fileManager, d -> { },
                        List.of("-proc:none"), null, sources);
                DocTrees docTrees = DocTrees.instance(task);
                for (CompilationUnitTree unit : task.parse()) {
                    collector.collect(unit, docTrees);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to parse sources under " + root, e);
        }
        return collector.toModel(projectName);
    }

    /** Production {@code .java} files, sorted for deterministic output. Skips build output and {@code src/test}. */
    List<Path> collectSources(Path root) {
        List<Path> files = new ArrayList<>();
        try {
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (dir.equals(root)) {
                        return FileVisitResult.CONTINUE;
                    }
                    String name = dir.getFileName().toString();
                    boolean testSources = "test".equals(name) && dir.getParent() != null
                            && "src".equals(dir.getParent().getFileName().toString());
                    if (name.startsWith(".") || SKIPPED_DIRECTORIES.contains(name) || testSources) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    String name = file.getFileName().toString();
                    if (attrs.isRegularFile() && name.endsWith(".java") && !name.equals("module-info.java")
                            && !name.equals("package-info.java") && attrs.size() <= MAX_FILE_BYTES) {
                        if (files.size() >= maxFiles) {
                            throw new IllegalStateException("More than " + maxFiles
                                    + " Java files found; narrow --source or raise the limit");
                        }
                        files.add(file);
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot scan " + root, e);
        }
        files.sort(null);
        return files;
    }

    /** Accumulates units, endpoints and rules across compilation units. */
    private static final class Collector {
        private final Path root;
        private final List<CodeUnit> units = new ArrayList<>();
        private final List<Endpoint> endpoints = new ArrayList<>();
        private final List<BusinessRule> rules = new ArrayList<>();
        /** Identity-based: two parameters with equal values in different handlers are distinct. */
        private final Set<ParameterInfo> unresolvedHandlerParameters = Collections.newSetFromMap(new IdentityHashMap<>());

        Collector(Path root) {
            this.root = root;
        }

        void collect(CompilationUnitTree unit, DocTrees docTrees) {
            Path file = Path.of(unit.getSourceFile().toUri());
            String relative = root.relativize(file).toString().replace('\\', '/');
            String hash = sha256(file);
            String packageName = unit.getPackageName() == null ? "" : unit.getPackageName().toString();
            TreePath unitPath = new TreePath(unit);
            for (Tree declaration : unit.getTypeDecls()) {
                if (declaration instanceof ClassTree type) {
                    collectType(type, new TreePath(unitPath, type), packageName, packageName, relative, hash, docTrees);
                }
            }
        }

        private void collectType(ClassTree type, TreePath path, String packageName, String qualifier,
                                 String sourceFile, String hash, DocTrees docTrees) {
            Optional<UnitKind> kind = kindOf(type);
            if (kind.isEmpty()) {
                return;
            }
            String simpleName = type.getSimpleName().toString();
            String qualifiedName = qualifier.isEmpty() ? simpleName : qualifier + "." + simpleName;
            Set<String> annotations = Annotations.names(type.getModifiers());
            List<String> supertypes = new ArrayList<>();
            if (type.getExtendsClause() != null) {
                supertypes.add(TypeName.parse(type.getExtendsClause().toString()).simpleName());
            }
            type.getImplementsClause().forEach(t -> supertypes.add(TypeName.parse(t.toString()).simpleName()));
            Layer layer = LayerClassifier.classify(simpleName, packageName, kind.get(), annotations, supertypes);

            JavadocText typeDoc = JavadocText.parse(docTrees.getDocComment(path));
            List<FieldInfo> fields = new ArrayList<>();
            List<MethodInfo> methods = new ArrayList<>();
            List<String> enumConstants = new ArrayList<>();
            Set<String> dependencies = new LinkedHashSet<>();
            List<String> basePaths = layer == Layer.CONTROLLER ? EndpointExtractor.basePaths(type.getModifiers()) : List.of();

            for (Tree member : type.getMembers()) {
                TreePath memberPath = new TreePath(path, member);
                if (member instanceof VariableTree variable) {
                    collectVariable(variable, kind.get(), typeDoc, docTrees, memberPath, fields, enumConstants, dependencies);
                } else if (member instanceof MethodTree method) {
                    collectMethod(method, kind.get(), simpleName, layer, basePaths, docTrees, memberPath,
                            methods, dependencies);
                } else if (member instanceof ClassTree nested) {
                    collectType(nested, memberPath, packageName, qualifiedName, sourceFile, hash, docTrees);
                }
            }
            dependencies.remove(simpleName);
            units.add(new CodeUnit(qualifiedName, simpleName, packageName, kind.get(), layer, typeDoc.description(),
                    fields, methods, enumConstants, dependencies, sourceFile, hash));
        }

        private void collectVariable(VariableTree variable, UnitKind kind, JavadocText typeDoc, DocTrees docTrees,
                                     TreePath path, List<FieldInfo> fields, List<String> enumConstants,
                                     Set<String> dependencies) {
            Set<Modifier> flags = variable.getModifiers().getFlags();
            String name = variable.getName().toString();
            if (kind == UnitKind.ENUM && isEnumConstant(variable)) {
                enumConstants.add(name);
                return;
            }
            if (flags.contains(Modifier.STATIC)) {
                return;
            }
            TypeName type = TypeName.parse(variable.getType().toString());
            String doc = JavadocText.parse(docTrees.getDocComment(path)).description();
            if (doc.isEmpty() && kind == UnitKind.RECORD) {
                doc = typeDoc.params().getOrDefault(name, "");
            }
            fields.add(new FieldInfo(name, type, Annotations.constraints(variable.getModifiers()), doc));
            addTypeNames(type, dependencies);
        }

        private void collectMethod(MethodTree method, UnitKind kind, String unitName, Layer layer,
                                   List<String> basePaths, DocTrees docTrees, TreePath path,
                                   List<MethodInfo> methods, Set<String> dependencies) {
            boolean constructor = method.getReturnType() == null;
            if (constructor) {
                method.getParameters().forEach(p -> addTypeNames(TypeName.parse(p.getType().toString()), dependencies));
            }
            if (method.getBody() != null && layer != Layer.DTO && layer != Layer.ENTITY) {
                new RuleExtractor(unitName, constructor ? unitName : method.getName().toString(), rules)
                        .scan(method.getBody(), null);
            }
            if (constructor || !isVisible(method.getModifiers(), kind)) {
                return;
            }
            JavadocText doc = JavadocText.parse(docTrees.getDocComment(path));
            List<ParameterInfo> parameters = new ArrayList<>();
            for (VariableTree parameter : method.getParameters()) {
                parameters.add(parameter(parameter, layer == Layer.CONTROLLER));
            }
            MethodInfo info = new MethodInfo(method.getName().toString(),
                    TypeName.parse(method.getReturnType().toString()), parameters, doc.description(),
                    List.copyOf(Annotations.names(method.getModifiers())));
            methods.add(info);
            if (layer == Layer.CONTROLLER) {
                endpoints.addAll(EndpointExtractor.extract(unitName, basePaths, method.getModifiers(), info));
            }
        }

        private ParameterInfo parameter(VariableTree parameter, boolean httpHandler) {
            String name = parameter.getName().toString();
            TypeName type = TypeName.parse(parameter.getType().toString());
            ModifiersTree modifiers = parameter.getModifiers();
            var constraints = Annotations.constraints(modifiers);
            for (AnnotationTree annotation : modifiers.getAnnotations()) {
                Map<String, List<String>> attributes = Annotations.attributes(annotation);
                switch (Annotations.simpleName(annotation)) {
                    case "PathVariable" -> {
                        return new ParameterInfo(name, type, ParamSource.PATH,
                                Annotations.first(annotation, "value", "name").orElse(name), true, constraints);
                    }
                    case "RequestParam", "RequestHeader" -> {
                        boolean required = !attributes.containsKey("defaultValue")
                                && !"Optional".equals(type.simpleName())
                                && !"false".equals(Annotations.first(annotation, "required").orElse("true"));
                        ParamSource source = "RequestParam".equals(Annotations.simpleName(annotation))
                                ? ParamSource.QUERY : ParamSource.HEADER;
                        return new ParameterInfo(name, type, source,
                                Annotations.first(annotation, "value", "name").orElse(name), required, constraints);
                    }
                    case "RequestBody" -> {
                        boolean required = !"false".equals(Annotations.first(annotation, "required").orElse("true"));
                        return new ParameterInfo(name, type, ParamSource.BODY, name, required, constraints);
                    }
                    default -> { /* not a binding annotation */ }
                }
            }
            // Spring binds un-annotated simple types as optional request parameters.
            ParamSource source = httpHandler && SCALAR_TYPES.contains(type.simpleName()) && !type.array()
                    ? ParamSource.QUERY : ParamSource.OTHER;
            ParameterInfo info = new ParameterInfo(name, type, source, name, false, constraints);
            if (httpHandler && source == ParamSource.OTHER) {
                // May still be a project enum, which Spring binds like a scalar; resolved once all files are read.
                unresolvedHandlerParameters.add(info);
            }
            return info;
        }

        ProjectModel toModel(String projectName) {
            Set<String> enums = new HashSet<>();
            units.stream().filter(u -> u.kind() == UnitKind.ENUM).forEach(u -> enums.add(u.simpleName()));
            List<Endpoint> boundEndpoints = endpoints.stream()
                    .map(e -> new Endpoint(e.method(), e.path(), e.controller(), bindEnums(e.handler(), enums),
                            e.responseType(), e.successStatus()))
                    .toList();
            List<CodeUnit> boundUnits = units.stream()
                    .map(u -> u.layer() != Layer.CONTROLLER ? u : new CodeUnit(u.qualifiedName(), u.simpleName(),
                            u.packageName(), u.kind(), u.layer(), u.javadoc(), u.fields(),
                            u.methods().stream().map(m -> bindEnums(m, enums)).toList(),
                            u.enumConstants(), u.dependencies(), u.sourceFile(), u.contentHash()))
                    .toList();
            return new ProjectModel(projectName, boundUnits, boundEndpoints, rules);
        }

        private MethodInfo bindEnums(MethodInfo method, Set<String> enums) {
            List<ParameterInfo> parameters = new ArrayList<>();
            boolean changed = false;
            for (ParameterInfo p : method.parameters()) {
                if (unresolvedHandlerParameters.contains(p) && !p.type().array() && enums.contains(p.type().simpleName())) {
                    parameters.add(new ParameterInfo(p.name(), p.type(), ParamSource.QUERY, p.externalName(), false,
                            p.constraints()));
                    changed = true;
                } else {
                    parameters.add(p);
                }
            }
            return changed ? new MethodInfo(method.name(), method.returnType(), parameters, method.javadoc(),
                    method.annotations()) : method;
        }

        private static boolean isVisible(ModifiersTree modifiers, UnitKind kind) {
            Set<Modifier> flags = modifiers.getFlags();
            if (kind == UnitKind.INTERFACE) {
                return !flags.contains(Modifier.PRIVATE) && !flags.contains(Modifier.STATIC);
            }
            return flags.contains(Modifier.PUBLIC);
        }

        private static boolean isEnumConstant(VariableTree variable) {
            // javac models enum constants as fields whose type is the enum and initializer a NewClassTree.
            return variable.getInitializer() != null
                    && variable.getInitializer().getKind() == Tree.Kind.NEW_CLASS
                    && variable.getModifiers().getFlags().containsAll(Set.of(Modifier.PUBLIC, Modifier.STATIC, Modifier.FINAL))
                    || variable.getType() == null;
        }

        private static Optional<UnitKind> kindOf(ClassTree type) {
            return switch (type.getKind()) {
                case CLASS -> Optional.of(UnitKind.CLASS);
                case INTERFACE -> Optional.of(UnitKind.INTERFACE);
                case RECORD -> Optional.of(UnitKind.RECORD);
                case ENUM -> Optional.of(UnitKind.ENUM);
                default -> Optional.empty();
            };
        }

        private static void addTypeNames(TypeName type, Set<String> into) {
            into.add(type.simpleName());
            type.arguments().forEach(argument -> addTypeNames(argument, into));
        }

        private static String sha256(Path file) {
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                return HexFormat.of().formatHex(digest.digest(Files.readAllBytes(file)));
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot read " + file, e);
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("SHA-256 not available", e);
            }
        }
    }
}
