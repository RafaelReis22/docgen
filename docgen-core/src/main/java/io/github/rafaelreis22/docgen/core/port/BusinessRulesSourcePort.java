package io.github.rafaelreis22.docgen.core.port;

import io.github.rafaelreis22.docgen.core.domain.BusinessRule;

import java.nio.file.Path;
import java.util.List;

/** Loads business rules written by the project owner (the "Business Rules" input of the AI step). */
public interface BusinessRulesSourcePort {

    List<BusinessRule> load(Path sourceRoot);
}
