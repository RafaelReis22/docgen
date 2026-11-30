package io.github.rafaelreis22.docgen.core.application.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecretRedactorTest {

    private final SecretRedactor redactor = new SecretRedactor();

    @Test
    void masksWellKnownTokenFormats() {
        String text = """
                aws AKIAABCDEFGHIJKLMNOP
                openai sk-proj-abcdefghijklmnopqrstuvwxyz012345
                github ghp_abcdefghijklmnopqrstuvwxyz0123456789
                jwt eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U
                """;

        String redacted = redactor.redact(text);

        assertFalse(redacted.contains("AKIAABCDEFGHIJKLMNOP"));
        assertFalse(redacted.contains("sk-proj-"));
        assertFalse(redacted.contains("ghp_"));
        assertFalse(redacted.contains("eyJhbGci"));
        assertEquals(4, redacted.split(java.util.regex.Pattern.quote(SecretRedactor.MASK), -1).length - 1);
    }

    @Test
    void masksAssignmentsAndUrlCredentials() {
        assertEquals("password=" + SecretRedactor.MASK, redactor.redact("password=hunter22"));
        assertEquals("apiKey: " + SecretRedactor.MASK + " // prod", redactor.redact("apiKey: \"abc def ghi\" // prod"));
        assertEquals("jdbc:postgresql://" + SecretRedactor.MASK + "@db:5432/app",
                redactor.redact("jdbc:postgresql://admin:s3cret@db:5432/app"));
    }

    @Test
    void masksPrivateKeyBlocks() {
        String pem = "-----BEGIN RSA PRIVATE KEY-----\nMIIEow\n-----END RSA PRIVATE KEY-----";
        assertEquals(SecretRedactor.MASK, redactor.redact(pem));
    }

    @Test
    void leavesOrdinaryDocumentationUntouched() {
        String text = "Returns the token count for an order. The password policy is described in ADR-7.";
        assertEquals(text, redactor.redact(text));
        assertTrue(redactor.redact("").isEmpty());
    }
}
