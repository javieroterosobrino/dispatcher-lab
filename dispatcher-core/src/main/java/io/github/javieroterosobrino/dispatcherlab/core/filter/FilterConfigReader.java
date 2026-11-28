package io.github.javieroterosobrino.dispatcherlab.core.filter;

import com.google.re2j.PatternSyntaxException;
import io.github.javieroterosobrino.dispatcherlab.core.Diagnostic;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Block;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Entry;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Scalar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the {@code /filter} section in a parsed configuration and turns it into {@link FilterRule}s.
 *
 * <p>The input may be a whole {@code dispatcher.any}/farm file, a {@code /filter { ... }} block, or
 * just the rules that normally live inside it (the contents of an AEM as a Cloud Service
 * {@code filters.any}).
 */
public final class FilterConfigReader {

    private FilterConfigReader() {
    }

    /** A {@code /filter} block located in the document, with the farm it belongs to. */
    public record Located(String farm, Block filter) {
    }

    /** Every {@code /filter} section in the document, in order. */
    public static List<Located> locate(Block document) {
        List<Located> found = new ArrayList<>();
        walk(document, null, null, found);
        if (found.isEmpty() && looksLikeRuleList(document)) {
            found.add(new Located(null, document));
        }
        return found;
    }

    /**
     * Reads the filter of the given farm, or of the first farm when {@code farm} is {@code null}.
     *
     * @throws FilterNotFoundException if there is no usable filter section
     */
    public static FilterConfig read(Block document, String farm) {
        List<Located> all = locate(document);
        if (all.isEmpty()) {
            boolean hasIncludes = containsInclude(document);
            throw new FilterNotFoundException(hasIncludes
                    ? "No /filter rules found. The configuration uses $include, which cannot be resolved here: paste the contents of the included filter file instead."
                    : "No /filter section or filter rules found in the configuration.");
        }

        Located selected = all.getFirst();
        if (farm != null && !farm.isBlank()) {
            String wanted = farm.startsWith("/") ? farm : "/" + farm;
            selected = all.stream().filter(l -> wanted.equals(l.farm())).findFirst()
                    .orElseThrow(() -> new FilterNotFoundException("Farm " + wanted + " has no /filter section."));
        }

        List<Diagnostic> diagnostics = new ArrayList<>();
        if (all.size() > 1) {
            diagnostics.add(Diagnostic.info("MULTIPLE_FARMS",
                    all.size() + " farms with a /filter section found; evaluating " + selected.farm() + ".",
                    selected.filter().line()));
        }
        List<FilterRule> rules = readRules(selected.filter(), diagnostics);
        if (rules.isEmpty()) {
            diagnostics.add(Diagnostic.warning("EMPTY_FILTER",
                    "The filter has no usable rules, so Dispatcher lets every request through.",
                    selected.filter().line()));
        }
        return new FilterConfig(selected.farm(), rules, diagnostics);
    }

    private static void walk(Block block, String parentName, String farm, List<Located> found) {
        for (Entry entry : block.entries()) {
            if (!(entry.value() instanceof Block child)) {
                continue;
            }
            if ("/filter".equals(entry.name())) {
                found.add(new Located(farm, child));
            } else {
                String childFarm = "/farms".equals(parentName) ? entry.name() : farm;
                walk(child, entry.name(), childFarm, found);
            }
        }
    }

    /** True when the block's children look like filter rules ({@code /0001 { /type ... }}). */
    private static boolean looksLikeRuleList(Block block) {
        return block.entries().stream().anyMatch(e ->
                e.value() instanceof Block child && child.get("/type").isPresent());
    }

    private static boolean containsInclude(Block block) {
        for (Entry entry : block.entries()) {
            if ("$include".equals(entry.name())) {
                return true;
            }
            if (entry.value() instanceof Block child && containsInclude(child)) {
                return true;
            }
        }
        return false;
    }

    private static List<FilterRule> readRules(Block filter, List<Diagnostic> diagnostics) {
        List<FilterRule> rules = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        for (Entry entry : filter.entries()) {
            if ("$include".equals(entry.name())) {
                diagnostics.add(Diagnostic.warning("UNRESOLVED_INCLUDE",
                        "$include " + describe(entry.value()) + " cannot be resolved here; paste the included rules instead.",
                        entry.line()));
                continue;
            }
            if (entry.name() == null || !(entry.value() instanceof Block body)) {
                diagnostics.add(Diagnostic.warning("NOT_A_RULE",
                        "Ignored " + describe(entry.value()) + ": filter rules look like /0001 { /type \"deny\" ... }.",
                        entry.line()));
                continue;
            }
            if (!seenIds.add(entry.name())) {
                diagnostics.add(Diagnostic.warning("DUPLICATE_RULE_NAME",
                        "Rule name " + entry.name() + " is used more than once.", entry.line()));
            }
            readRule(entry.name(), body, entry.line(), diagnostics).ifPresent(rules::add);
        }
        return rules;
    }

    private static Optional<FilterRule> readRule(String id, Block body, int line, List<Diagnostic> diagnostics) {
        FilterRule.Type type = null;
        Map<FilterProperty, ValuePattern> conditions = new LinkedHashMap<>();
        boolean valid = true;

        for (Entry property : body.entries()) {
            String key = property.name();
            if (key == null) {
                diagnostics.add(Diagnostic.warning("NOT_A_PROPERTY",
                        "Rule " + id + ": ignored anonymous value " + describe(property.value()) + ".", property.line()));
                continue;
            }
            if (!(property.value() instanceof Scalar scalar)) {
                diagnostics.add(Diagnostic.error("INVALID_VALUE",
                        "Rule " + id + ": " + key + " must be a single value, not a block. Rule ignored.", property.line()));
                valid = false;
                continue;
            }
            if ("/type".equals(key)) {
                switch (scalar.value().toLowerCase(Locale.ROOT)) {
                    case "allow" -> type = FilterRule.Type.ALLOW;
                    case "deny" -> type = FilterRule.Type.DENY;
                    default -> {
                        diagnostics.add(Diagnostic.error("INVALID_TYPE",
                                "Rule " + id + ": /type must be \"allow\" or \"deny\", not \"" + scalar.value() + "\". Rule ignored.",
                                property.line()));
                        valid = false;
                    }
                }
                continue;
            }

            Optional<FilterProperty> filterProperty = FilterProperty.fromKey(key);
            if (filterProperty.isEmpty()) {
                diagnostics.add(Diagnostic.warning("UNKNOWN_PROPERTY",
                        "Rule " + id + ": unknown property " + key + " is ignored. Valid properties: /type, /glob, /method, /url, /query, /protocol, /path, /selectors, /extension, /suffix.",
                        property.line()));
                continue;
            }
            if (filterProperty.get() == FilterProperty.GLOB) {
                diagnostics.add(Diagnostic.info("DEPRECATED_GLOB",
                        "Rule " + id + ": /glob matches the raw request line and is discouraged; prefer /method, /url, /path, /extension...",
                        property.line()));
            }
            if (conditions.containsKey(filterProperty.get())) {
                diagnostics.add(Diagnostic.warning("DUPLICATE_PROPERTY",
                        "Rule " + id + ": " + key + " is set twice; the last value is used.", property.line()));
            }
            try {
                ValuePattern pattern = scalar.isRegex() ? ValuePattern.regex(scalar.value()) : ValuePattern.glob(scalar.value());
                conditions.put(filterProperty.get(), pattern);
            } catch (PatternSyntaxException e) {
                diagnostics.add(Diagnostic.error("INVALID_REGEX",
                        "Rule " + id + ": invalid regular expression '" + scalar.value() + "' (" + e.getDescription() + "). Rule ignored.",
                        property.line()));
                valid = false;
            }
        }

        if (type == null && valid) {
            diagnostics.add(Diagnostic.error("MISSING_TYPE",
                    "Rule " + id + " has no /type \"allow\" or \"deny\". Rule ignored.", line));
        }
        if (type == null || !valid) {
            return Optional.empty();
        }
        return Optional.of(new FilterRule(id, type, conditions, line));
    }

    private static String describe(AnyNode node) {
        return node instanceof Scalar s ? "\"" + s.value() + "\"" : "block";
    }
}
