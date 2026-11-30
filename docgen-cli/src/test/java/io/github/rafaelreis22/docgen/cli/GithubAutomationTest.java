package io.github.rafaelreis22.docgen.cli;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the GitHub Action and workflows: GitHub only validates them when they run, so the
 * security-relevant properties are checked here instead.
 */
@SuppressWarnings("unchecked")
class GithubAutomationTest {

    private static final Path REPO = Path.of("..");
    private static final Path ACTION = REPO.resolve(".github/actions/docgen/action.yml");
    private static final Path CI = REPO.resolve(".github/workflows/ci.yml");
    private static final Path DEMO = REPO.resolve(".github/workflows/docgen-demo.yml");

    private static Map<String, Object> load(Path file) throws IOException {
        return new Yaml().load(Files.readString(file));
    }

    private static List<Map<String, Object>> actionSteps() throws IOException {
        return (List<Map<String, Object>>) ((Map<String, Object>) load(ACTION).get("runs")).get("steps");
    }

    private static List<Map<String, Object>> allWorkflowSteps(Path workflow) throws IOException {
        List<Map<String, Object>> steps = new ArrayList<>();
        Map<String, Object> jobs = (Map<String, Object>) load(workflow).get("jobs");
        jobs.values().forEach(job -> steps.addAll((List<Map<String, Object>>) ((Map<String, Object>) job).get("steps")));
        return steps;
    }

    @Test
    void actionIsCompositeAndDeclaresItsInputs() throws IOException {
        Map<String, Object> action = load(ACTION);

        assertEquals("composite", ((Map<String, Object>) action.get("runs")).get("using"));
        Map<String, Object> inputs = (Map<String, Object>) action.get("inputs");
        for (String input : List.of("source", "output", "language", "max-llm-calls", "llm-model", "llm-base-url",
                "llm-api-key", "create-pull-request")) {
            assertTrue(inputs.containsKey(input), "missing input " + input);
            assertTrue(((Map<String, Object>) inputs.get(input)).containsKey("description"), input + " needs a description");
        }
    }

    @Test
    void runScriptsNeverInterpolateExpressions() throws IOException {
        List<Map<String, Object>> steps = new ArrayList<>(actionSteps());
        steps.addAll(allWorkflowSteps(CI));
        steps.addAll(allWorkflowSteps(DEMO));

        for (Map<String, Object> step : steps) {
            Object run = step.get("run");
            if (run != null) {
                assertFalse(run.toString().contains("${{"),
                        "use env: instead of ${{ }} inside run (script injection): " + step.get("name"));
            }
        }
    }

    @Test
    void apiKeyReachesTheCliOnlyThroughTheEnvironment() throws IOException {
        Map<String, Object> generate = actionSteps().stream()
                .filter(s -> String.valueOf(s.get("run")).contains("generate"))
                .findFirst().orElseThrow(() -> new AssertionError("no step runs docgen generate"));

        Map<String, Object> env = (Map<String, Object>) generate.get("env");
        assertEquals("${{ inputs.llm-api-key }}", env.get("DOCGEN_LLM_API_KEY"));
        assertFalse(String.valueOf(generate.get("run")).toLowerCase().contains("api-key"));
    }

    @Test
    void externalActionsArePinnedToAFullCommitSha() throws IOException {
        List<Map<String, Object>> steps = new ArrayList<>(actionSteps());
        steps.addAll(allWorkflowSteps(CI));
        steps.addAll(allWorkflowSteps(DEMO));

        for (Map<String, Object> step : steps) {
            Object uses = step.get("uses");
            if (uses != null && !uses.toString().startsWith("./")) {
                // Tags can be moved by whoever controls the action's repository; a commit SHA cannot.
                assertTrue(uses.toString().matches("[\\w.-]+/[\\w./-]+@[0-9a-f]{40}"), "not pinned to a SHA: " + uses);
            }
        }
    }

    @Test
    void dependabotKeepsPinnedActionsAndMavenDependenciesUpToDate() throws IOException {
        Map<String, Object> config = load(REPO.resolve(".github/dependabot.yml"));
        List<Map<String, Object>> updates = (List<Map<String, Object>>) config.get("updates");

        assertEquals(List.of("github-actions", "maven"),
                updates.stream().map(u -> (String) u.get("package-ecosystem")).sorted().toList());
    }

    @Test
    void ciIsReadOnlyAndRunsTheFullBuild() throws IOException {
        Map<String, Object> ci = load(CI);

        assertEquals(Map.of("contents", "read"), ci.get("permissions"));
        assertTrue(allWorkflowSteps(CI).stream().anyMatch(s -> String.valueOf(s.get("run")).contains("mvn -B verify")));
    }

    @Test
    void demoWorkflowHasOnlyThePermissionsAPullRequestNeedsAndCannotLoop() throws IOException {
        Map<String, Object> demo = load(DEMO);

        assertEquals(Map.of("contents", "write", "pull-requests", "write"), demo.get("permissions"));
        // SnakeYAML (YAML 1.1) reads the bare key `on` as boolean true.
        Map<String, Object> on = (Map<String, Object>) (demo.containsKey("on") ? demo.get("on") : demo.get(true));
        List<String> paths = (List<String>) ((Map<String, Object>) on.get("push")).get("paths");
        assertTrue(paths.contains("!examples/sample-api/docs/**"),
                "merging the generated docs must not trigger another generation");
        assertTrue(allWorkflowSteps(DEMO).stream().anyMatch(s -> "./.github/actions/docgen".equals(s.get("uses"))));
    }
}
