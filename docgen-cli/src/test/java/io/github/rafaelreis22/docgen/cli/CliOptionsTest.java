package io.github.rafaelreis22.docgen.cli;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CliOptionsTest {

    @Test
    void appliesDefaults() throws Exception {
        CliOptions options = CliOptions.parse("generate", "--source", "app");

        assertEquals(Path.of("app"), options.source());
        assertEquals(Path.of("app", "docs", "generated"), options.output());
        assertEquals("docgen/business-rules.md", options.rulesFile());
        assertEquals("English", options.language());
        assertEquals(CliOptions.DEFAULT_MAX_LLM_CALLS, options.maxLlmCalls());
        assertFalse(options.noAi());
        assertFalse(options.help());
    }

    @Test
    void parsesEveryOption() throws Exception {
        CliOptions options = CliOptions.parse("generate", "--source", "s", "--output", "o", "--project-name", "Shop",
                "--rules-file", "rules.md", "--language", "Portuguese", "--no-ai", "--max-llm-calls", "0",
                "--cache-dir", "c");

        assertEquals(Path.of("o"), options.output());
        assertEquals("Shop", options.projectName());
        assertEquals("rules.md", options.rulesFile());
        assertEquals("Portuguese", options.language());
        assertTrue(options.noAi());
        assertEquals(0, options.maxLlmCalls());
        assertEquals(Path.of("c"), options.cacheDir());
    }

    @Test
    void recognisesHelp() throws Exception {
        assertTrue(CliOptions.parse("--help").help());
        assertTrue(CliOptions.parse("generate", "-h").help());
    }

    @Test
    void rejectsInvalidInput() {
        assertThrows(CliOptions.UsageException.class, () -> CliOptions.parse());
        assertThrows(CliOptions.UsageException.class, () -> CliOptions.parse("publish"));
        assertThrows(CliOptions.UsageException.class, () -> CliOptions.parse("generate"));
        assertThrows(CliOptions.UsageException.class, () -> CliOptions.parse("generate", "--source"));
        assertThrows(CliOptions.UsageException.class, () -> CliOptions.parse("generate", "--source", "--no-ai"));
        assertThrows(CliOptions.UsageException.class, () -> CliOptions.parse("generate", "--source", "s", "--bogus"));
        assertThrows(CliOptions.UsageException.class,
                () -> CliOptions.parse("generate", "--source", "s", "--max-llm-calls", "-1"));
    }
}
