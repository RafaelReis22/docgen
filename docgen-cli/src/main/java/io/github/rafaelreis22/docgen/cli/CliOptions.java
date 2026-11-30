package io.github.rafaelreis22.docgen.cli;

import io.github.rafaelreis22.docgen.infra.rules.FileBusinessRulesSource;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Iterator;

/** Parsed command line. Kept dependency-free on purpose: the CLI has only a handful of flags. */
record CliOptions(Path source,
                  Path output,
                  String projectName,
                  String rulesFile,
                  String language,
                  boolean noAi,
                  int maxLlmCalls,
                  Path cacheDir,
                  boolean help) {

    static final int DEFAULT_MAX_LLM_CALLS = 40;

    static final String USAGE = """
            Usage: docgen generate --source <dir> [options]

            Generates Technical Documentation, an API Reference (OpenAPI 3.1 + Markdown) and an
            Architectural Overview (Mermaid) for a Spring-style Java project.

            Options:
              --source <dir>         Project root to analyse (required)
              --output <dir>         Output directory (default: <source>/docs/generated)
              --project-name <name>  Name used in titles (default: source directory name)
              --rules-file <path>    Business rules Markdown, relative to --source
                                     (default: docgen/business-rules.md)
              --language <lang>      Language of AI-written prose (default: English)
              --no-ai                Deterministic output only; nothing is sent to an LLM
              --max-llm-calls <n>    Budget of paid LLM calls per run (default: 40)
              --cache-dir <dir>      LLM answer cache (default: .docgen-cache)
              -h, --help             Show this help

            Environment (AI mode):
              DOCGEN_LLM_MODEL       Model name, e.g. gpt-4o-mini or llama3.1 (required for AI)
              DOCGEN_LLM_BASE_URL    OpenAI-compatible base URL (default: https://api.openai.com/v1)
              DOCGEN_LLM_API_KEY     API key (optional for localhost servers such as Ollama)
              DOCGEN_LLM_TIMEOUT_SECONDS  Per-request timeout (default: 60)
            """;

    static final class UsageException extends Exception {
        private static final long serialVersionUID = 1L;

        UsageException(String message) {
            super(message);
        }
    }

    static CliOptions parse(String... args) throws UsageException {
        Iterator<String> it = Arrays.asList(args).iterator();
        if (!it.hasNext()) {
            throw new UsageException("Missing command");
        }
        String command = it.next();
        if (command.equals("-h") || command.equals("--help")) {
            return helpOnly();
        }
        if (!command.equals("generate")) {
            throw new UsageException("Unknown command: " + command);
        }
        Path source = null;
        Path output = null;
        String projectName = null;
        String rulesFile = FileBusinessRulesSource.DEFAULT_LOCATION;
        String language = "English";
        boolean noAi = false;
        int maxCalls = DEFAULT_MAX_LLM_CALLS;
        Path cacheDir = Path.of(".docgen-cache");

        while (it.hasNext()) {
            String flag = it.next();
            switch (flag) {
                case "--source" -> source = Path.of(value(it, flag));
                case "--output" -> output = Path.of(value(it, flag));
                case "--project-name" -> projectName = value(it, flag);
                case "--rules-file" -> rulesFile = value(it, flag);
                case "--language" -> language = value(it, flag);
                case "--no-ai" -> noAi = true;
                case "--max-llm-calls" -> maxCalls = nonNegativeInt(value(it, flag), flag);
                case "--cache-dir" -> cacheDir = Path.of(value(it, flag));
                case "-h", "--help" -> {
                    return helpOnly();
                }
                default -> throw new UsageException("Unknown option: " + flag);
            }
        }
        if (source == null) {
            throw new UsageException("--source is required");
        }
        if (output == null) {
            output = source.resolve("docs").resolve("generated");
        }
        return new CliOptions(source, output, projectName, rulesFile, language, noAi, maxCalls, cacheDir, false);
    }

    private static CliOptions helpOnly() {
        return new CliOptions(null, null, null, null, null, true, 0, null, true);
    }

    private static String value(Iterator<String> it, String flag) throws UsageException {
        if (!it.hasNext()) {
            throw new UsageException(flag + " requires a value");
        }
        String value = it.next();
        if (value.startsWith("--")) {
            throw new UsageException(flag + " requires a value");
        }
        return value;
    }

    private static int nonNegativeInt(String raw, String flag) throws UsageException {
        try {
            int value = Integer.parseInt(raw);
            if (value < 0) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException e) {
            throw new UsageException(flag + " must be a non-negative integer");
        }
    }
}
