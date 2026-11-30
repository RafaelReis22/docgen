package io.github.rafaelreis22.docgen.infra.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.rafaelreis22.docgen.core.port.LlmException;
import io.github.rafaelreis22.docgen.core.port.LlmPort;
import io.github.rafaelreis22.docgen.core.port.LlmRequest;
import io.github.rafaelreis22.docgen.core.port.LlmResponse;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Client for the {@code /chat/completions} API shape, which OpenAI, Ollama ({@code /v1}), Groq,
 * OpenRouter, LM Studio and others expose. Retries transient failures with exponential backoff.
 */
public final class OpenAiCompatibleLlmClient implements LlmPort {

    private static final Set<Integer> RETRYABLE = Set.of(408, 429, 500, 502, 503, 504);
    private static final Duration MAX_BACKOFF = Duration.ofSeconds(30);

    /**
     * @param baseUrl e.g. {@code https://api.openai.com/v1} or {@code http://localhost:11434/v1}
     * @param apiKey  may be blank for local servers
     */
    public record Config(URI baseUrl, String apiKey, String model, Duration timeout, int maxRetries) {
        public Config {
            Objects.requireNonNull(baseUrl, "baseUrl");
            Objects.requireNonNull(timeout, "timeout");
            if (model == null || model.isBlank()) {
                throw new IllegalArgumentException("An LLM model name is required");
            }
            if (maxRetries < 0) {
                throw new IllegalArgumentException("maxRetries must be >= 0");
            }
            String scheme = baseUrl.getScheme() == null ? "" : baseUrl.getScheme().toLowerCase();
            if (!scheme.equals("https") && !(scheme.equals("http") && isLoopback(baseUrl.getHost()))) {
                // Plain HTTP would expose the API key and project content on the network.
                throw new IllegalArgumentException(
                        "LLM base URL must use https (http is allowed only for localhost): " + baseUrl);
            }
            apiKey = apiKey == null ? "" : apiKey.strip();
        }

        /** Never print the API key, e.g. when a Config ends up in a log or exception message. */
        @Override
        public String toString() {
            return "Config[baseUrl=" + baseUrl + ", model=" + model + ", apiKey=" + (apiKey.isEmpty() ? "none" : "***")
                    + ", timeout=" + timeout + ", maxRetries=" + maxRetries + "]";
        }
    }

    /** Indirection so tests do not actually sleep. */
    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    private final Config config;
    private final HttpClient http;
    private final Sleeper sleeper;
    private final ObjectMapper mapper = new ObjectMapper();

    public OpenAiCompatibleLlmClient(Config config) {
        this(config, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .proxy(ProxySelector.getDefault())
                .build(), d -> Thread.sleep(d.toMillis()));
    }

    OpenAiCompatibleLlmClient(Config config, HttpClient http, Sleeper sleeper) {
        this.config = Objects.requireNonNull(config, "config");
        this.http = Objects.requireNonNull(http, "http");
        this.sleeper = Objects.requireNonNull(sleeper, "sleeper");
    }

    @Override
    public String modelId() {
        return config.baseUrl().getHost() + "/" + config.model();
    }

    @Override
    public LlmResponse complete(LlmRequest request) {
        HttpRequest httpRequest = buildRequest(request);
        LlmException lastFailure = null;
        for (int attempt = 0; attempt <= config.maxRetries(); attempt++) {
            try {
                HttpResponse<String> response = http.send(httpRequest, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status / 100 == 2) {
                    return new LlmResponse(extractContent(response.body()), false);
                }
                lastFailure = new LlmException("LLM endpoint returned HTTP " + status + ": " + abbreviate(response.body()));
                if (!RETRYABLE.contains(status)) {
                    throw lastFailure;
                }
                backoff(attempt, response.headers().firstValue("Retry-After"));
            } catch (IOException e) {
                lastFailure = new LlmException("LLM request failed: " + e.getMessage(), e);
                backoff(attempt, Optional.empty());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new LlmException("Interrupted while calling the LLM", e);
            }
        }
        throw lastFailure;
    }

    private HttpRequest buildRequest(LlmRequest request) {
        ObjectNode body = mapper.createObjectNode();
        body.put("model", config.model());
        body.put("temperature", 0.2);
        ArrayNode messages = body.putArray("messages");
        messages.addObject().put("role", "system").put("content", request.system());
        messages.addObject().put("role", "user").put("content", request.user());

        HttpRequest.Builder builder = HttpRequest.newBuilder(endpoint())
                .timeout(config.timeout())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        if (!config.apiKey().isEmpty()) {
            builder.header("Authorization", "Bearer " + config.apiKey());
        }
        return builder.build();
    }

    private URI endpoint() {
        String base = config.baseUrl().toString();
        return URI.create((base.endsWith("/") ? base : base + "/") + "chat/completions");
    }

    private String extractContent(String body) {
        JsonNode content;
        try {
            content = mapper.readTree(body).path("choices").path(0).path("message").path("content");
        } catch (IOException e) {
            throw new LlmException("LLM response is not valid JSON", e);
        }
        if (!content.isTextual()) {
            throw new LlmException("Unexpected LLM response shape (no choices[0].message.content)");
        }
        return content.asText();
    }

    private void backoff(int attempt, Optional<String> retryAfter) {
        if (attempt >= config.maxRetries()) {
            return;
        }
        Duration wait = retryAfter.flatMap(OpenAiCompatibleLlmClient::seconds)
                .orElse(Duration.ofSeconds(1L << Math.min(attempt, 5)));
        try {
            sleeper.sleep(wait.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : wait);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("Interrupted while waiting to retry", e);
        }
    }

    private static Optional<Duration> seconds(String header) {
        try {
            long value = Long.parseLong(header.trim());
            return value >= 0 ? Optional.of(Duration.ofSeconds(value)) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static String abbreviate(String body) {
        String flat = body == null ? "" : body.replaceAll("\\s+", " ").strip();
        return flat.length() <= 300 ? flat : flat.substring(0, 300) + "…";
    }

    private static boolean isLoopback(String host) {
        if (host == null) {
            return false;
        }
        if (host.equalsIgnoreCase("localhost")) {
            return true;
        }
        // Only literal IP addresses are accepted, so no DNS lookup happens here.
        boolean ipv4 = host.matches("\\d{1,3}(\\.\\d{1,3}){3}");
        boolean ipv6 = host.contains(":") && host.matches("[\\[\\]0-9a-fA-F:.]+");
        if (!ipv4 && !ipv6) {
            return false;
        }
        try {
            return InetAddress.getByName(host.replace("[", "").replace("]", "")).isLoopbackAddress();
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
