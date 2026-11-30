package io.github.rafaelreis22.docgen.cli;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** End-to-end: real parser, renderers and file system; LLM replaced by a local HTTP server. */
class DocGenCliTest {

    private static final Path SAMPLE = Path.of("..", "examples", "sample-api");

    @TempDir
    Path tmp;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(Map<String, String> env, String... args) {
        return new DocGenCli(env, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8)).run(args);
    }

    private String stdout() {
        return out.toString(StandardCharsets.UTF_8);
    }

    private String stderr() {
        return err.toString(StandardCharsets.UTF_8);
    }

    @Test
    void generatesTheThreeDeliverablesWithoutAi() throws IOException {
        Path output = tmp.resolve("docs");

        int exit = run(Map.of(), "generate", "--source", SAMPLE.toString(), "--output", output.toString(), "--no-ai");

        assertEquals(DocGenCli.OK, exit, stderr());
        assertTrue(Files.readString(output.resolve("api-reference/openapi.yaml")).contains("/api/orders/{id}/cancel:"));
        assertTrue(Files.readString(output.resolve("technical/README.md")).contains("Only active customers can place orders."));
        assertTrue(Files.readString(output.resolve("architecture/README.md")).contains("n_OrderController --> n_OrderService"));
        assertTrue(Files.exists(output.resolve("README.md")));
        assertTrue(stdout().contains("endpoints: 6"));
    }

    @Test
    void disablesAiWhenNoModelIsConfigured() {
        int exit = run(Map.of(), "generate", "--source", SAMPLE.toString(), "--output", tmp.toString());

        assertEquals(DocGenCli.OK, exit);
        assertTrue(stdout().contains("AI disabled: DOCGEN_LLM_MODEL is not set"));
    }

    @Test
    void disablesAiWhenARemoteProviderHasNoKey() {
        int exit = run(Map.of("DOCGEN_LLM_MODEL", "gpt-x"), "generate", "--source", SAMPLE.toString(),
                "--output", tmp.toString());

        assertEquals(DocGenCli.OK, exit);
        assertTrue(stdout().contains("AI disabled: DOCGEN_LLM_API_KEY is not set for api.openai.com"));
    }

    @Test
    void refusesPlainHttpToRemoteProviders() {
        int exit = run(Map.of("DOCGEN_LLM_MODEL", "m", "DOCGEN_LLM_BASE_URL", "http://llm.example.com/v1",
                "DOCGEN_LLM_API_KEY", "k"), "generate", "--source", SAMPLE.toString(), "--output", tmp.toString());

        assertEquals(DocGenCli.FAILURE, exit);
        assertTrue(stderr().contains("must use https"));
    }

    @Test
    void reportsUsageErrorsWithExitCode2() {
        assertEquals(DocGenCli.USAGE, run(Map.of(), "generate"));
        assertTrue(stderr().contains("--source is required"));
        assertTrue(stderr().contains("Usage: docgen generate"));
    }

    @Test
    void failsCleanlyWhenTheSourceDoesNotExist() {
        assertEquals(DocGenCli.FAILURE, run(Map.of(), "generate", "--source", tmp.resolve("missing").toString(), "--no-ai"));
        assertTrue(stderr().contains("Source root is not a directory"));
    }

    @Test
    void usesTheLlmAndItsCacheEndToEnd() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            calls.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            byte[] body = ("{\"choices\":[{\"message\":{\"content\":"
                    + "\"{\\\"summary\\\":\\\"AI summary\\\",\\\"description\\\":\\\"AI description.\\\","
                    + "\\\"overview\\\":\\\"AI overview.\\\"}\"}}]}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            Map<String, String> env = new HashMap<>();
            env.put("DOCGEN_LLM_MODEL", "local-model");
            env.put("DOCGEN_LLM_BASE_URL", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
            Path output = tmp.resolve("docs");
            String[] args = {"generate", "--source", SAMPLE.toString(), "--output", output.toString(),
                    "--cache-dir", tmp.resolve("cache").toString()};

            assertEquals(DocGenCli.OK, run(env, args), stderr());
            int firstRunCalls = calls.get();
            assertTrue(firstRunCalls > 0);
            assertTrue(Files.readString(output.resolve("architecture/README.md")).contains("AI overview."));
            assertTrue(Files.readString(output.resolve("api-reference/openapi.yaml")).contains("summary: AI summary"));

            assertEquals(DocGenCli.OK, run(env, args), stderr());
            assertEquals(firstRunCalls, calls.get(), "second run on unchanged code is served from the cache");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void writesAGithubStepSummaryWhenRunningInActions() throws IOException {
        Path summary = tmp.resolve("summary.md");

        run(Map.of("GITHUB_STEP_SUMMARY", summary.toString()), "generate", "--source", SAMPLE.toString(),
                "--output", tmp.resolve("docs").toString(), "--no-ai");

        String content = Files.readString(summary);
        assertTrue(content.startsWith("### DocGen"));
        assertTrue(content.contains("| 16 | 6 | 10 |"));
        assertFalse(stderr().contains("warning"));
    }
}
