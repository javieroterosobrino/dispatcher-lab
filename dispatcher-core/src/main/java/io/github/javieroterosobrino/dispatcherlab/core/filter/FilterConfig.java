package io.github.javieroterosobrino.dispatcherlab.core.filter;

import io.github.javieroterosobrino.dispatcherlab.core.Diagnostic;

import java.util.List;

/**
 * The {@code /filter} section of one farm, ready to evaluate.
 *
 * @param farm        farm name (e.g. {@code /publishfarm}), or {@code null} if the input was a bare filter block
 * @param rules       usable rules in declaration order (invalid rules are left out and reported)
 * @param diagnostics problems found while reading the section
 */
public record FilterConfig(String farm, List<FilterRule> rules, List<Diagnostic> diagnostics) {

    public FilterConfig {
        rules = List.copyOf(rules);
        diagnostics = List.copyOf(diagnostics);
    }
}
