package io.github.rafaelreis22.docgen.cli;

import io.github.rafaelreis22.docgen.core.application.GenerateDocsUseCase;
import io.github.rafaelreis22.docgen.core.application.GenerationReport;
import io.github.rafaelreis22.docgen.core.application.GenerationRequest;
import io.github.rafaelreis22.docgen.core.application.ai.DescriptionEnricher;
import io.github.rafaelreis22.docgen.core.application.ai.PromptAssembler;
import io.github.rafaelreis22.docgen.core.application.ai.SecretRedactor;
import io.github.rafaelreis22.docgen.core.port.LlmPort;
import io.github.rafaelreis22.docgen.infra.llm.CachingLlmClient;
import io.github.rafaelreis22.docgen.infra.llm.OpenAiCompatibleLlmClient;
import io.github.rafaelreis22.docgen.infra.output.FileSystemArtifactWriter;
import io.github.rafaelreis22.docgen.infra.parser.JavacSourceParser;
import io.github.rafaelreis22.docgen.infra.rules.FileBusinessRulesSource;

import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/** Composition root: wires adapters into the use case and reports the outcome. */
public final class DocGenCli {

    static final int OK = 0;
    static final int FAILURE = 1;
    static final int USAGE = 2;
    static final String DEFAULT_BASE_URL = "https://api.openai.com/v1";

    private final Map<String, String> env;
    private final PrintStream out;
    private final PrintStream err;

    DocGenCli(Map<String, String> env, PrintStream out, PrintStream err) {
        this.env = env;
        this.out = out;
        this.err = err;
    }

    public static void main(String[] args) {
        System.exit(new DocGenCli(System.getenv(), System.out, System.err).run(args));
    }

    int run(String... args) {
        CliOptions options;
        try {
            options = CliOptions.parse(args);
        } catch (CliOptions.UsageException e) {
            err.println("error: " + e.getMessage());
            err.println();
            err.print(CliOptions.USAGE);
            return USAGE;
        }
        if (options.help()) {
            out.print(CliOptions.USAGE);
            return OK;
        }
        try {
            Supplier<DescriptionEnricher> enricher = enricherFactory(options);
            GenerateDocsUseCase useCase = new GenerateDocsUseCase(
                    new JavacSourceParser(),
                    new FileBusinessRulesSource(options.rulesFile()),
                    new FileSystemArtifactWriter(),
                    enricher);
            GenerationReport report = useCase.execute(
                    new GenerationRequest(options.source(), options.output(), options.projectName()));
            printReport(report, options.output());
            writeStepSummary(report);
            return OK;
        } catch (RuntimeException e) {
            err.println("error: " + e.getMessage());
            return FAILURE;
        }
    }

    private Supplier<DescriptionEnricher> enricherFactory(CliOptions options) {
        Optional<LlmPort> llm = options.noAi() ? Optional.empty() : configureLlm(options);
        if (llm.isEmpty()) {
            return DescriptionEnricher::deterministicOnly;
        }
        PromptAssembler assembler = new PromptAssembler(options.language(), new SecretRedactor());
        return () -> new DescriptionEnricher(llm.get(), assembler, options.maxLlmCalls());
    }

    private Optional<LlmPort> configureLlm(CliOptions options) {
        String model = env.getOrDefault("DOCGEN_LLM_MODEL", "").strip();
        if (model.isEmpty()) {
            out.println("AI disabled: DOCGEN_LLM_MODEL is not set. Generating deterministic documentation.");
            return Optional.empty();
        }
        String baseUrl = env.getOrDefault("DOCGEN_LLM_BASE_URL", "").strip();
        URI uri = URI.create(baseUrl.isEmpty() ? DEFAULT_BASE_URL : baseUrl);
        String apiKey = env.getOrDefault("DOCGEN_LLM_API_KEY", "");
        Duration timeout = Duration.ofSeconds(parsePositive(env.get("DOCGEN_LLM_TIMEOUT_SECONDS"), 60));

        // Validates the URL scheme (https, or http for localhost only).
        OpenAiCompatibleLlmClient.Config config = new OpenAiCompatibleLlmClient.Config(uri, apiKey, model, timeout, 2);
        if (config.apiKey().isEmpty() && !"http".equalsIgnoreCase(uri.getScheme())) {
            out.println("AI disabled: DOCGEN_LLM_API_KEY is not set for " + uri.getHost()
                    + ". Generating deterministic documentation.");
            return Optional.empty();
        }
        out.println("AI enabled: " + uri.getHost() + " / " + model + " (budget " + options.maxLlmCalls() + " calls)");
        return Optional.of(new CachingLlmClient(new OpenAiCompatibleLlmClient(config),
                options.cacheDir().resolve("llm-cache.json")));
    }

    private void printReport(GenerationReport report, Path output) {
        out.println("Documentation written to " + output.toAbsolutePath().normalize());
        out.printf("  components: %d, endpoints: %d, business rules: %d%n",
                report.units(), report.endpoints(), report.businessRules());
        report.artifacts().forEach(a -> out.println("  - " + a));
        DescriptionEnricher.Stats ai = report.ai();
        if (ai.aiEnabled()) {
            out.printf("  AI: %d paid calls, %d cache hits, %d failures, %d rejected answers, %d skipped by budget%n",
                    ai.paidCalls(), ai.cacheHits(), ai.failures(), ai.rejected(), ai.skippedByBudget());
            if (ai.aborted()) {
                out.println("  AI stopped after repeated failures; remaining prose is deterministic. Last error: "
                        + ai.lastError());
            }
        }
    }

    /** In GitHub Actions, also surfaces the outcome on the run's summary page. */
    private void writeStepSummary(GenerationReport report) {
        String summaryFile = env.get("GITHUB_STEP_SUMMARY");
        if (summaryFile == null || summaryFile.isBlank()) {
            return;
        }
        DescriptionEnricher.Stats ai = report.ai();
        String markdown = "### DocGen\n\n| Components | Endpoints | Business rules | AI paid calls | AI cache hits | AI failures |\n"
                + "|---|---|---|---|---|---|\n"
                + "| " + report.units() + " | " + report.endpoints() + " | " + report.businessRules() + " | "
                + ai.paidCalls() + " | " + ai.cacheHits() + " | " + ai.failures() + " |\n";
        try {
            Files.writeString(Path.of(summaryFile), markdown, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            err.println("warning: could not write GitHub step summary: " + e.getMessage());
        }
    }

    private static long parsePositive(String raw, long fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            long value = Long.parseLong(raw.strip());
            return value > 0 ? value : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
