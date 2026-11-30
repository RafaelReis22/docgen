package io.github.rafaelreis22.docgen.infra.llm;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.rafaelreis22.docgen.core.port.LlmPort;
import io.github.rafaelreis22.docgen.core.port.LlmRequest;
import io.github.rafaelreis22.docgen.core.port.LlmResponse;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Persists answers keyed by SHA-256(model + full prompt). Unchanged code produces an identical
 * prompt, so re-running on a new commit only pays for what actually changed.
 * The cache file never stores prompts, only their hashes and the model's answers.
 */
public final class CachingLlmClient implements LlmPort {

    static final long MAX_CACHE_BYTES = 20L * 1024 * 1024;

    private final LlmPort delegate;
    private final Path cacheFile;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, String> entries;

    public CachingLlmClient(LlmPort delegate, Path cacheFile) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.cacheFile = cacheFile.toAbsolutePath().normalize();
        this.entries = load();
    }

    @Override
    public String modelId() {
        return delegate.modelId();
    }

    @Override
    public Optional<LlmResponse> cached(LlmRequest request) {
        return Optional.ofNullable(entries.get(key(request))).map(text -> new LlmResponse(text, true));
    }

    @Override
    public LlmResponse complete(LlmRequest request) {
        String key = key(request);
        String hit = entries.get(key);
        if (hit != null) {
            return new LlmResponse(hit, true);
        }
        LlmResponse response = delegate.complete(request);
        entries.put(key, response.text());
        persist();
        return response;
    }

    @Override
    public void discard(LlmRequest request) {
        if (entries.remove(key(request)) != null) {
            persist();
        }
    }

    int size() {
        return entries.size();
    }

    private String key(LlmRequest request) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(delegate.modelId().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(request.system().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(request.user().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private Map<String, String> load() {
        if (!Files.isRegularFile(cacheFile)) {
            return new TreeMap<>();
        }
        try {
            if (Files.size(cacheFile) > MAX_CACHE_BYTES) {
                return new TreeMap<>();
            }
            Map<String, String> loaded = mapper.readValue(cacheFile.toFile(), new TypeReference<TreeMap<String, String>>() {
            });
            return loaded == null ? new TreeMap<>() : new TreeMap<>(loaded);
        } catch (IOException e) {
            // A corrupt cache only costs extra calls; never fail the run because of it.
            return new TreeMap<>();
        }
    }

    private void persist() {
        try {
            Path parent = cacheFile.getParent();
            Files.createDirectories(parent);
            Path temp = Files.createTempFile(parent, "llm-cache", ".tmp");
            mapper.writerWithDefaultPrettyPrinter().writeValue(temp.toFile(), entries);
            Files.move(temp, cacheFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write LLM cache " + cacheFile, e);
        }
    }
}
