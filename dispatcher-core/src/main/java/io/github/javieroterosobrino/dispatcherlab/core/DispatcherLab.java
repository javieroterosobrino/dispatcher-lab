package io.github.javieroterosobrino.dispatcherlab.core;

import io.github.javieroterosobrino.dispatcherlab.core.any.AnyParser;
import io.github.javieroterosobrino.dispatcherlab.core.filter.FilterConfig;
import io.github.javieroterosobrino.dispatcherlab.core.filter.FilterConfigReader;
import io.github.javieroterosobrino.dispatcherlab.core.filter.FilterEvaluator;
import io.github.javieroterosobrino.dispatcherlab.core.filter.FilterEvaluator.FilterResult;
import io.github.javieroterosobrino.dispatcherlab.core.request.DispatcherRequest;
import io.github.javieroterosobrino.dispatcherlab.core.request.InvalidRequestException;
import io.github.javieroterosobrino.dispatcherlab.core.request.RequestParser;

import java.util.List;
import java.util.Locale;

/**
 * Entry point: parse a configuration once and evaluate several test requests against it.
 *
 * <pre>{@code
 * EvaluationReport report = DispatcherLab.evaluate(anyFile, List.of("GET /content/site/en.html"), null);
 * }</pre>
 */
public final class DispatcherLab {

    private DispatcherLab() {
    }

    /** Same as {@link #evaluate(String, List, String, Locale)} with English messages. */
    public static EvaluationReport evaluate(String configuration, List<String> requests, String farm) {
        return evaluate(configuration, requests, farm, Locale.ENGLISH);
    }

    /**
     * @param configuration Dispatcher configuration ({@code .any} syntax)
     * @param requests      test requests, one per element (see {@link RequestParser})
     * @param farm          farm to evaluate, or {@code null} for the first one
     * @param locale        language of diagnostics and request errors (Spanish or English)
     * @throws io.github.javieroterosobrino.dispatcherlab.core.any.AnyParseException          on syntax errors
     * @throws io.github.javieroterosobrino.dispatcherlab.core.filter.FilterNotFoundException if there are no filter rules
     */
    public static EvaluationReport evaluate(String configuration, List<String> requests, String farm, Locale locale) {
        FilterConfig filter = FilterConfigReader.read(AnyParser.parse(configuration), farm, locale);
        List<RequestOutcome> outcomes = requests.stream().map(r -> evaluateOne(filter, r, locale)).toList();
        return new EvaluationReport(filter.farm(), filter.rules().size(), filter.diagnostics(), outcomes);
    }

    private static RequestOutcome evaluateOne(FilterConfig filter, String input, Locale locale) {
        try {
            DispatcherRequest request = RequestParser.parse(input);
            return new RequestOutcome(input, request, FilterEvaluator.evaluate(filter, request), null);
        } catch (InvalidRequestException e) {
            return new RequestOutcome(input, null, null, e.localizedMessage(locale));
        }
    }

    /**
     * @param farm        evaluated farm, or {@code null} for a bare filter block
     * @param ruleCount   number of usable filter rules
     * @param diagnostics configuration warnings
     * @param results     one outcome per test request, in input order
     */
    public record EvaluationReport(String farm, int ruleCount, List<Diagnostic> diagnostics, List<RequestOutcome> results) {
        public EvaluationReport {
            diagnostics = List.copyOf(diagnostics);
            results = List.copyOf(results);
        }
    }

    /**
     * Either {@code request} and {@code filter} are set, or {@code error} explains why the request
     * line could not be parsed.
     */
    public record RequestOutcome(String input, DispatcherRequest request, FilterResult filter, String error) {
    }
}
