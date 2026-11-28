package io.github.javieroterosobrino.dispatcherlab.core.filter;

import io.github.javieroterosobrino.dispatcherlab.core.request.DispatcherRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Evaluates a request against a {@link FilterConfig} with Dispatcher semantics:
 * <ul>
 *   <li>every rule is checked, top to bottom;</li>
 *   <li>the <strong>last</strong> rule that matches decides;</li>
 *   <li>if no rule matches, the request is allowed (which is why filters start with a deny-all rule).</li>
 * </ul>
 * All rules are traced, not only the deciding one, so users can see exactly why a later rule won.
 */
public final class FilterEvaluator {

    private FilterEvaluator() {
    }

    public static FilterResult evaluate(FilterConfig config, DispatcherRequest request) {
        List<RuleTrace> trace = new ArrayList<>(config.rules().size());
        FilterRule decidingRule = null;

        for (FilterRule rule : config.rules()) {
            List<ConditionTrace> conditions = new ArrayList<>(rule.conditions().size());
            boolean matched = true;
            for (Map.Entry<FilterProperty, ValuePattern> condition : rule.conditions().entrySet()) {
                String actual = condition.getKey().valueOf(request);
                ValuePattern pattern = condition.getValue();
                boolean conditionMatched = pattern.matches(actual);
                matched &= conditionMatched;
                conditions.add(new ConditionTrace(condition.getKey().key(), pattern.source(), pattern.kind(), actual, conditionMatched));
            }
            if (matched) {
                decidingRule = rule;
            }
            trace.add(new RuleTrace(rule.id(), rule.type(), rule.line(), matched, conditions));
        }

        if (decidingRule == null) {
            return new FilterResult(true, null, 0, trace);
        }
        return new FilterResult(decidingRule.type() == FilterRule.Type.ALLOW, decidingRule.id(), decidingRule.line(), trace);
    }

    /**
     * Outcome of the filter for one request.
     *
     * @param allowed           whether Dispatcher would forward the request
     * @param decidingRule      id of the last matching rule, or {@code null} when none matched (default allow)
     * @param decidingRuleLine  line of the deciding rule, or 0
     * @param trace             every rule in order with its match details
     */
    public record FilterResult(boolean allowed, String decidingRule, int decidingRuleLine, List<RuleTrace> trace) {
        public FilterResult {
            trace = List.copyOf(trace);
        }
    }

    public record RuleTrace(String rule, FilterRule.Type type, int line, boolean matched, List<ConditionTrace> conditions) {
        public RuleTrace {
            conditions = List.copyOf(conditions);
        }
    }

    /**
     * @param property {@code /extension}, {@code /url}, ...
     * @param pattern  pattern as written in the configuration
     * @param kind     {@code glob} or {@code regex}
     * @param actual   value taken from the request
     * @param matched  whether the pattern matched that value
     */
    public record ConditionTrace(String property, String pattern, String kind, String actual, boolean matched) {
    }
}
