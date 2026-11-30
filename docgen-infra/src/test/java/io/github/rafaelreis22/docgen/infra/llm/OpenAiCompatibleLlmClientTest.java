package io.github.rafaelreis22.docgen.infra.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.github.rafaelreis22.docgen.core.port.LlmException;
import io.github.rafaelreis22.docgen.core.port.LlmRequest;
import io.github.rafaelreis22.docgen.core.port.LlmResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the client against a real local HTTP server; no network access needed. */
class OpenAiCompatibleLlmClientTest {

    private record Reply(int status, String body, Map<String, String> headers) {
    }

    private record Received(String path, String authorization, String body) {
    }

    private static final LlmRequest REQUEST = new LlmRequest("system prompt", "user prompt");

    private final Deque<Reply> replies = new ArrayDeque<>();
    private final List<Received> received = new ArrayList<>();
    private final List<Duration> sleeps = new ArrayList<>();
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            received.add(new Received(exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            Reply reply = replies.isEmpty() ? new Reply(500, "no scripted reply", Map.of()) : replies.poll();
            reply.headers().forEach((k, v) -> exchange.getResponseHeaders().add(k, v));
            byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(reply.status(), bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private OpenAiCompatibleLlmClient client(String apiKey, int maxRetries) {
        URI base = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
        OpenAiCompatibleLlmClient.Config config =
                new OpenAiCompatibleLlmClient.Config(base, apiKey, "test-model", Duration.ofSeconds(5), maxRetries);
        return new OpenAiCompatibleLlmClient(config, HttpClient.newHttpClient(), sleeps::add);
    }

    private static Reply ok(String content) {
        return new Reply(200, "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":"
                + new ObjectMapper().valueToTree(content) + "}}]}", Map.of());
    }

    @Test
    void sendsAChatCompletionRequestAndReturnsTheContent() throws IOException {
        replies.add(ok("{\"summary\":\"hi\"}"));

        LlmResponse response = client("secret-key", 0).complete(REQUEST);

        assertEquals("{\"summary\":\"hi\"}", response.text());
        assertFalse(response.fromCache());
        Received request = received.getFirst();
        assertEquals("/v1/chat/completions", request.path());
        assertEquals("Bearer secret-key", request.authorization());
        JsonNode body = new ObjectMapper().readTree(request.body());
        assertEquals("test-model", body.get("model").asText());
        assertEquals("system", body.get("messages").get(0).get("role").asText());
        assertEquals("system prompt", body.get("messages").get(0).get("content").asText());
        assertEquals("user prompt", body.get("messages").get(1).get("content").asText());
    }

    @Test
    void omitsTheAuthorizationHeaderWithoutAKey() {
        replies.add(ok("x"));

        client("", 0).complete(REQUEST);

        assertNull(received.getFirst().authorization());
    }

    @Test
    void retriesTransientFailuresHonouringRetryAfter() {
        replies.add(new Reply(503, "busy", Map.of("Retry-After", "3")));
        replies.add(new Reply(429, "slow down", Map.of()));
        replies.add(ok("finally"));

        LlmResponse response = client("k", 2).complete(REQUEST);

        assertEquals("finally", response.text());
        assertEquals(3, received.size());
        assertEquals(List.of(Duration.ofSeconds(3), Duration.ofSeconds(2)), sleeps);
    }

    @Test
    void doesNotRetryClientErrors() {
        replies.add(new Reply(401, "{\"error\":\"invalid api key\"}", Map.of()));

        LlmException error = assertThrows(LlmException.class, () -> client("bad", 3).complete(REQUEST));

        assertTrue(error.getMessage().contains("HTTP 401"));
        assertEquals(1, received.size());
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void givesUpAfterMaxRetries() {
        for (int i = 0; i < 3; i++) {
            replies.add(new Reply(500, "boom", Map.of()));
        }

        LlmException error = assertThrows(LlmException.class, () -> client("k", 2).complete(REQUEST));

        assertTrue(error.getMessage().contains("HTTP 500"));
        assertEquals(3, received.size());
        assertEquals(2, sleeps.size(), "no sleep after the final attempt");
    }

    @Test
    void rejectsResponsesWithoutMessageContent() {
        replies.add(new Reply(200, "{\"choices\":[]}", Map.of()));

        assertThrows(LlmException.class, () -> client("k", 0).complete(REQUEST));
    }

    @Test
    void refusesPlainHttpForRemoteHosts() {
        Duration t = Duration.ofSeconds(1);
        assertThrows(IllegalArgumentException.class,
                () -> new OpenAiCompatibleLlmClient.Config(URI.create("http://api.example.com/v1"), "k", "m", t, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new OpenAiCompatibleLlmClient.Config(URI.create("http://dead/v1"), "k", "m", t, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new OpenAiCompatibleLlmClient.Config(URI.create("https://api.example.com/v1"), "k", " ", t, 0));
        // Allowed: TLS anywhere, plain HTTP on loopback (e.g. Ollama).
        new OpenAiCompatibleLlmClient.Config(URI.create("https://api.example.com/v1"), "k", "m", t, 0);
        new OpenAiCompatibleLlmClient.Config(URI.create("http://localhost:11434/v1"), "", "m", t, 0);
        new OpenAiCompatibleLlmClient.Config(URI.create("http://[::1]:11434/v1"), "", "m", t, 0);
    }

    @Test
    void neverPrintsTheApiKey() {
        var config = new OpenAiCompatibleLlmClient.Config(URI.create("https://api.example.com/v1"),
                "sk-super-secret", "m", Duration.ofSeconds(1), 0);

        assertFalse(config.toString().contains("sk-super-secret"));
    }
}
