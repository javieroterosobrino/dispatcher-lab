package io.github.javieroterosobrino.dispatcherlab.core.filter;

import com.google.re2j.PatternSyntaxException;
import io.github.javieroterosobrino.dispatcherlab.core.Diagnostic;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Block;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Entry;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Scalar;
import io.github.javieroterosobrino.dispatcherlab.core.i18n.Messages;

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
 * {@code filters.any}). Diagnostics are written in the requested language.
 */
public final class FilterConfigReader {

    private final Locale locale;
    private final List<Diagnostic> diagnostics = new ArrayList<>();

    private FilterConfigReader(Locale locale) {
        this.locale = locale;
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

    /** Same as {@link #read(Block, String, Locale)} with English diagnostics. */
    public static FilterConfig read(Block document, String farm) {
        return read(document, farm, Locale.ENGLISH);
    }

    /**
     * Reads the filter of the given farm, or of the first farm when {@code farm} is {@code null}.
     *
     * @throws FilterNotFoundException if there is no usable filter section
     */
    public static FilterConfig read(Block document, String farm, Locale locale) {
        return new FilterConfigReader(locale).doRead(document, farm);
    }

    private FilterConfig doRead(Block document, String farm) {
        List<Located> all = locate(document);
        if (all.isEmpty()) {
            throw new FilterNotFoundException(containsInclude(document) ? "filter.notFoundIncludes" : "filter.notFound");
        }

        Located selected = all.getFirst();
        if (farm != null && !farm.isBlank()) {
            String wanted = farm.startsWith("/") ? farm : "/" + farm;
            selected = all.stream().filter(l -> wanted.equals(l.farm())).findFirst()
                    .orElseThrow(() -> new FilterNotFoundException("filter.farmWithoutFilter", wanted));
        }

        if (all.size() > 1) {
            info("MULTIPLE_FARMS", selected.filter().line(), "diag.multipleFarms", all.size(), selected.farm());
        }
        List<FilterRule> rules = readRules(selected.filter());
        if (rules.isEmpty()) {
            warning("EMPTY_FILTER", selected.filter().line(), "diag.emptyFilter");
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

    private List<FilterRule> readRules(Block filter) {
        List<FilterRule> rules = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        for (Entry entry : filter.entries()) {
            if ("$include".equals(entry.name())) {
                warning("UNRESOLVED_INCLUDE", entry.line(), "diag.unresolvedInclude", describe(entry.value()));
                continue;
            }
            if (entry.name() == null || !(entry.value() instanceof Block body)) {
                warning("NOT_A_RULE", entry.line(), "diag.notARule", describe(entry.value()));
                continue;
            }
            if (!seenIds.add(entry.name())) {
                warning("DUPLICATE_RULE_NAME", entry.line(), "diag.duplicateRuleName", entry.name());
            }
            readRule(entry.name(), body, entry.line()).ifPresent(rules::add);
        }
        return rules;
    }

    private Optional<FilterRule> readRule(String id, Block body, int line) {
        FilterRule.Type type = null;
        Map<FilterProperty, ValuePattern> conditions = new LinkedHashMap<>();
        boolean valid = true;

        for (Entry property : body.entries()) {
            String key = property.name();
            if (key == null) {
                warning("NOT_A_PROPERTY", property.line(), "diag.notAProperty", id, describe(property.value()));
                continue;
            }
            if (!(property.value() instanceof Scalar scalar)) {
                error("INVALID_VALUE", property.line(), "diag.invalidValue", id, key);
                valid = false;
                continue;
            }
            if ("/type".equals(key)) {
                switch (scalar.value().toLowerCase(Locale.ROOT)) {
                    case "allow" -> type = FilterRule.Type.ALLOW;
                    case "deny" -> type = FilterRule.Type.DENY;
                    default -> {
                        error("INVALID_TYPE", property.line(), "diag.invalidType", id, scalar.value());
                        valid = false;
                    }
                }
                continue;
            }

            Optional<FilterProperty> filterProperty = FilterProperty.fromKey(key);
            if (filterProperty.isEmpty()) {
                warning("UNKNOWN_PROPERTY", property.line(), "diag.unknownProperty", id, key);
                continue;
            }
            if (filterProperty.get() == FilterProperty.GLOB) {
                info("DEPRECATED_GLOB", property.line(), "diag.deprecatedGlob", id);
            }
            if (conditions.containsKey(filterProperty.get())) {
                warning("DUPLICATE_PROPERTY", property.line(), "diag.duplicateProperty", id, key);
            }
            try {
                ValuePattern pattern = scalar.isRegex() ? ValuePattern.regex(scalar.value()) : ValuePattern.glob(scalar.value());
                conditions.put(filterProperty.get(), pattern);
            } catch (PatternSyntaxException e) {
                error("INVALID_REGEX", property.line(), "diag.invalidRegex", id, scalar.value(), e.getDescription());
                valid = false;
            }
        }

        if (type == null && valid) {
            error("MISSING_TYPE", line, "diag.missingType", id);
        }
        if (type == null || !valid) {
            return Optional.empty();
        }
        return Optional.of(new FilterRule(id, type, conditions, line));
    }

    private String describe(AnyNode node) {
        return node instanceof Scalar s ? "\"" + s.value() + "\"" : Messages.get(locale, "word.block");
    }

    private void info(String code, int line, String key, Object... args) {
        diagnostics.add(Diagnostic.info(code, Messages.get(locale, key, args), line));
    }

    private void warning(String code, int line, String key, Object... args) {
        diagnostics.add(Diagnostic.warning(code, Messages.get(locale, key, args), line));
    }

    private void error(String code, int line, String key, Object... args) {
        diagnostics.add(Diagnostic.error(code, Messages.get(locale, key, args), line));
    }
}
