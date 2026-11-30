package io.github.rafaelreis22.docgen.infra.rules;

import io.github.rafaelreis22.docgen.core.domain.BusinessRule;
import io.github.rafaelreis22.docgen.core.port.BusinessRulesSourcePort;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads team-written rules from a Markdown file inside the analysed repository
 * (default {@code docgen/business-rules.md}). Each bullet becomes one rule; without bullets,
 * each paragraph does. Headings are ignored.
 */
public final class FileBusinessRulesSource implements BusinessRulesSourcePort {

    public static final String DEFAULT_LOCATION = "docgen/business-rules.md";
    static final long MAX_BYTES = 64 * 1024;
    private static final Pattern BULLET = Pattern.compile("^\\s*(?:[-*+]|\\d+[.)])\\s+(.*)$");

    private final String relativeLocation;

    public FileBusinessRulesSource() {
        this(DEFAULT_LOCATION);
    }

    public FileBusinessRulesSource(String relativeLocation) {
        this.relativeLocation = relativeLocation;
    }

    @Override
    public List<BusinessRule> load(Path sourceRoot) {
        Path root = sourceRoot.toAbsolutePath().normalize();
        Path file = root.resolve(relativeLocation).normalize();
        if (!file.startsWith(root)) {
            throw new IllegalArgumentException("Rules file must be inside the source root: " + relativeLocation);
        }
        // Refuse symlinks so a crafted repository cannot make us read (and send to an LLM) files outside it.
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return List.of();
        }
        try {
            if (Files.size(file) > MAX_BYTES) {
                throw new IllegalArgumentException("Rules file exceeds " + MAX_BYTES + " bytes: " + relativeLocation);
            }
            return parse(Files.readString(file, StandardCharsets.UTF_8), file.getFileName().toString());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }

    static List<BusinessRule> parse(String markdown, String origin) {
        List<String> bullets = new ArrayList<>();
        List<String> paragraphs = new ArrayList<>();
        StringBuilder paragraph = new StringBuilder();
        for (String line : markdown.split("\\R")) {
            Matcher bullet = BULLET.matcher(line);
            if (bullet.matches()) {
                flush(paragraph, paragraphs);
                bullets.add(bullet.group(1).strip());
            } else if (line.isBlank() || line.stripLeading().startsWith("#")) {
                flush(paragraph, paragraphs);
            } else {
                paragraph.append(paragraph.isEmpty() ? "" : " ").append(line.strip());
            }
        }
        flush(paragraph, paragraphs);
        List<String> chosen = bullets.isEmpty() ? paragraphs : bullets;
        return chosen.stream()
                .filter(text -> !text.isBlank())
                .map(text -> new BusinessRule(BusinessRule.Origin.DOCUMENT, origin, text))
                .toList();
    }

    private static void flush(StringBuilder paragraph, List<String> into) {
        if (!paragraph.isEmpty()) {
            into.add(paragraph.toString());
            paragraph.setLength(0);
        }
    }
}
