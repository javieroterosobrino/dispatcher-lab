package io.github.javieroterosobrino.dispatcherlab.core.filter;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One rule of a {@code /filter} section, e.g.
 * <pre>
 * /0100 { /type "allow" /method "GET" /extension '(html|json)' }
 * </pre>
 * A rule matches a request when <em>all</em> of its conditions match. A rule with no conditions
 * matches every request.
 *
 * @param id         the rule name, e.g. {@code /0100}
 * @param type       allow or deny
 * @param conditions conditions in declaration order
 * @param line       1-based line of the rule in the configuration
 */
public record FilterRule(String id, Type type, Map<FilterProperty, ValuePattern> conditions, int line) {

    public enum Type { ALLOW, DENY }

    public FilterRule {
        conditions = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(conditions));
    }
}
