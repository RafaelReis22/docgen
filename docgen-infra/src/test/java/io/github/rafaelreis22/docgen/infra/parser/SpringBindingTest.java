package io.github.rafaelreis22.docgen.infra.parser;

import io.github.rafaelreis22.docgen.core.domain.ParamSource;
import io.github.rafaelreis22.docgen.core.domain.ParameterInfo;
import io.github.rafaelreis22.docgen.core.domain.ProjectModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Parameter binding cases where Spring MVC's behaviour must be mirrored exactly. */
class SpringBindingTest {

    @TempDir
    Path tmp;

    private List<ParameterInfo> parametersOf(String controllerBody) throws IOException {
        Path pkg = Files.createDirectories(tmp.resolve("src/main/java/demo"));
        Files.writeString(pkg.resolve("Color.java"), "package demo; public enum Color { RED, BLUE }");
        Files.writeString(pkg.resolve("DemoController.java"), """
                package demo;
                import java.util.Optional;
                @RestController
                public class DemoController {
                %s
                }
                """.formatted(controllerBody));
        ProjectModel model = new JavacSourceParser().parse(tmp, "demo");
        return model.endpoints().getFirst().handler().parameters();
    }

    @Test
    void unannotatedProjectEnumIsAnOptionalQueryParameter() throws IOException {
        ParameterInfo color = parametersOf("""
                    @GetMapping("/items")
                    public String list(Color color) { return ""; }
                """).getFirst();

        assertEquals(ParamSource.QUERY, color.source());
        assertFalse(color.required());
    }

    @Test
    void optionalRequestParamIsNotRequired() throws IOException {
        ParameterInfo q = parametersOf("""
                    @GetMapping("/search")
                    public String search(@RequestParam Optional<String> q) { return ""; }
                """).getFirst();

        assertEquals(ParamSource.QUERY, q.source());
        assertFalse(q.required(), "Spring treats Optional<T> request params as not required");
    }

    @Test
    void optionalRequestHeaderIsNotRequired() throws IOException {
        ParameterInfo trace = parametersOf("""
                    @GetMapping("/ping")
                    public String ping(@RequestHeader("X-Trace") Optional<String> trace) { return ""; }
                """).getFirst();

        assertEquals(ParamSource.HEADER, trace.source());
        assertFalse(trace.required());
    }
}
