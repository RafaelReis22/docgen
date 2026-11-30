package io.github.rafaelreis22.docgen.core.domain;

/** Where an HTTP handler parameter is bound from. {@code OTHER} covers framework-injected values. */
public enum ParamSource {
    PATH, QUERY, HEADER, BODY, OTHER
}
