package io.github.rafaelreis22.docgen.infra.rules;

import io.github.rafaelreis22.docgen.core.domain.BusinessRule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileBusinessRulesSourceTest {

    @TempDir
    Path tmp;

    @Test
    void eachBulletIsOneRuleAndHeadingsAreIgnored() {
        List<BusinessRule> rules = FileBusinessRulesSource.parse("""
                # Rules
                Intro paragraph that is ignored when bullets exist.

                - Only active customers can order.
                * Orders above 50k need approval.
                1. Refunds take 5 days.
                """, "business-rules.md");

        assertEquals(List.of("Only active customers can order.", "Orders above 50k need approval.", "Refunds take 5 days."),
                rules.stream().map(BusinessRule::text).toList());
        assertTrue(rules.stream().allMatch(r -> r.origin() == BusinessRule.Origin.DOCUMENT));
    }

    @Test
    void paragraphsAreRulesWhenThereAreNoBullets() {
        List<BusinessRule> rules = FileBusinessRulesSource.parse("First rule\ncontinues.\n\nSecond rule.", "r.md");

        assertEquals(List.of("First rule continues.", "Second rule."), rules.stream().map(BusinessRule::text).toList());
    }

    @Test
    void missingFileMeansNoRules() {
        assertTrue(new FileBusinessRulesSource().load(tmp).isEmpty());
    }

    @Test
    void readsTheDefaultLocation() throws IOException {
        Files.createDirectories(tmp.resolve("docgen"));
        Files.writeString(tmp.resolve("docgen/business-rules.md"), "- Rule A");

        assertEquals("Rule A", new FileBusinessRulesSource().load(tmp).getFirst().text());
    }

    @Test
    void refusesLocationsOutsideTheSourceRoot() {
        assertThrows(IllegalArgumentException.class, () -> new FileBusinessRulesSource("../../etc/passwd").load(tmp));
    }

    @Test
    void ignoresSymlinksSoNothingOutsideTheRepoIsSentToTheLlm() throws IOException {
        Path outside = Files.writeString(Files.createTempFile("secret", ".md"), "- leaked");
        Files.createDirectories(tmp.resolve("docgen"));
        Files.createSymbolicLink(tmp.resolve("docgen/business-rules.md"), outside);

        assertTrue(new FileBusinessRulesSource().load(tmp).isEmpty());
    }
}
