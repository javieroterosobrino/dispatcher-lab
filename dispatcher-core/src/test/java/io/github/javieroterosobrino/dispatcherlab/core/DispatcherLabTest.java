package io.github.javieroterosobrino.dispatcherlab.core;

import io.github.javieroterosobrino.dispatcherlab.core.DispatcherLab.EvaluationReport;
import io.github.javieroterosobrino.dispatcherlab.core.DispatcherLab.RequestOutcome;
import io.github.javieroterosobrino.dispatcherlab.core.filter.FilterEvaluator.ConditionTrace;
import io.github.javieroterosobrino.dispatcherlab.core.filter.FilterEvaluator.RuleTrace;
import io.github.javieroterosobrino.dispatcherlab.core.filter.FilterNotFoundException;
import io.github.javieroterosobrino.dispatcherlab.core.filter.FilterRule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class DispatcherLabTest {

    /** A typical publish farm filter: deny everything, then open up what the site needs. */
    static final String PUBLISH_FILTER = """
            /farms {
              /publishfarm {
                /filter {
                  /0001 { /type "deny" /url "*" }
                  /0010 { /type "allow" /method '(GET|HEAD)' /path "/content/*" /extension '(html|json|jpe?g|png|svg)' }
                  /0020 { /type "allow" /method "GET" /url "/etc.clientlibs/*" }
                  /0030 { /type "deny" /selectors '(feed|rss|pages|languages|blueprint|infinity|tidy|sysview|docview|query|[0-9-]+|jcr:content)' /extension '(json|xml|html|feed)' }
                  /0040 { /type "deny" /path "/content/*" /query "debug=*" }
                  /0050 { /type "allow" /method "POST" /path "/content/*" /selectors "form" /extension "html" }
                }
              }
            }
            """;

    @ParameterizedTest(name = "{0} -> {1} by {2}")
    @CsvSource(delimiter = '|', value = {
            "GET /content/site/en.html                       | true  | /0010",
            "HEAD /content/site/en.html                      | true  | /0010",
            "GET /content/site/en.model.json                 | true  | /0010",
            "GET /content/site/en.infinity.json              | false | /0030",
            "GET /content/site/en.2.json                     | false | /0030",
            "GET /content/site/en.tidy.infinity.json         | true  | /0010",
            "GET /content/site/en.html?debug=layout          | false | /0040",
            "POST /content/site/en.html                      | false | /0001",
            "POST /content/site/contact.form.html            | true  | /0050",
            "GET /system/console/bundles                     | false | /0001",
            "GET /etc.clientlibs/site/clientlibs/main.min.css | true  | /0020",
            "GET /content/dam/site/logo.png                  | true  | /0010",
    })
    void lastMatchingRuleWins(String request, boolean allowed, String decidingRule) {
        RequestOutcome outcome = evaluate(PUBLISH_FILTER, request);

        assertThat(outcome.error()).isNull();
        assertThat(outcome.filter().allowed()).isEqualTo(allowed);
        assertThat(outcome.filter().decidingRule()).isEqualTo(decidingRule);
    }

    @Test
    void multiSelectorRequestSlipsThroughAnchoredSelectorRule() {
        // "tidy.infinity" as a whole does not match the alternation, so /0030 does not fire.
        // Exactly the kind of gap this tool is meant to reveal.
        RequestOutcome outcome = evaluate(PUBLISH_FILTER, "GET /content/site/en.tidy.infinity.json");

        RuleTrace denySelectors = outcome.filter().trace().get(3);
        assertThat(denySelectors.rule()).isEqualTo("/0030");
        assertThat(denySelectors.matched()).isFalse();
        assertThat(denySelectors.conditions().getFirst())
                .isEqualTo(new ConditionTrace("/selectors",
                        "(feed|rss|pages|languages|blueprint|infinity|tidy|sysview|docview|query|[0-9-]+|jcr:content)",
                        "regex", "tidy.infinity", false));
    }

    @Test
    void tracesEveryRuleWithConditionDetails() {
        RequestOutcome outcome = evaluate(PUBLISH_FILTER, "GET /content/site/en.infinity.json");
        List<RuleTrace> trace = outcome.filter().trace();

        assertThat(trace).extracting(RuleTrace::rule).containsExactly("/0001", "/0010", "/0020", "/0030", "/0040", "/0050");
        assertThat(trace).extracting(RuleTrace::matched).containsExactly(true, true, false, true, false, false);
        assertThat(trace.get(1).type()).isEqualTo(FilterRule.Type.ALLOW);
        assertThat(trace.get(1).line()).isEqualTo(5);
        assertThat(trace.get(2).conditions()).extracting(ConditionTrace::property, ConditionTrace::actual, ConditionTrace::matched)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("/method", "GET", true),
                        org.assertj.core.groups.Tuple.tuple("/url", "/content/site/en.infinity.json", false));
        assertThat(outcome.filter().decidingRuleLine()).isEqualTo(7);
    }

    @Test
    void reportsFarmAndRuleCount() {
        EvaluationReport report = DispatcherLab.evaluate(PUBLISH_FILTER, List.of("/content/a.html"), null);

        assertThat(report.farm()).isEqualTo("/publishfarm");
        assertThat(report.ruleCount()).isEqualTo(6);
        assertThat(report.diagnostics()).isEmpty();
    }

    @Test
    void acceptsBareRuleList() {
        String rules = """
                /0001 { /type "deny" /glob "*" }
                /0002 { /type "allow" /glob "GET /content/*" }
                """;
        EvaluationReport report = DispatcherLab.evaluate(rules, List.of("/content/a.html", "POST /content/a.html"), null);

        assertThat(report.farm()).isNull();
        assertThat(report.results()).extracting(r -> r.filter().allowed()).containsExactly(true, false);
        assertThat(report.diagnostics()).extracting(Diagnostic::code).containsOnly("DEPRECATED_GLOB");
    }

    @Test
    void noMatchingRuleMeansAllowed() {
        RequestOutcome outcome = evaluate("/filter { /0001 { /type \"deny\" /extension \"php\" } }", "/content/a.html");

        assertThat(outcome.filter().allowed()).isTrue();
        assertThat(outcome.filter().decidingRule()).isNull();
        assertThat(outcome.filter().decidingRuleLine()).isZero();
    }

    @Test
    void ruleWithoutConditionsMatchesEverything() {
        assertThat(evaluate("/filter { /0001 { /type \"deny\" } }", "/anything").filter().allowed()).isFalse();
    }

    @Test
    void globSupportsQuestionMarkAndEscapesRegexCharacters() {
        String config = "/filter { /0001 { /type \"deny\" /url \"*\" } /0002 { /type \"allow\" /url \"/a(b)?.html\" } }";

        assertThat(evaluate(config, "/a(b)x.html").filter().allowed()).isTrue();
        assertThat(evaluate(config, "/a(b).html").filter().allowed()).isFalse();
        assertThat(evaluate(config, "/abx.html").filter().allowed()).isFalse();
    }

    @Test
    void selectsFarmByName() {
        String config = """
                /farms {
                  /author { /filter { /0001 { /type "allow" } } }
                  /publish { /filter { /0001 { /type "deny" } } }
                }
                """;

        EvaluationReport first = DispatcherLab.evaluate(config, List.of("/a"), null);
        EvaluationReport publish = DispatcherLab.evaluate(config, List.of("/a"), "publish");

        assertThat(first.farm()).isEqualTo("/author");
        assertThat(first.diagnostics()).extracting(Diagnostic::code).containsExactly("MULTIPLE_FARMS");
        assertThat(publish.farm()).isEqualTo("/publish");
        assertThat(publish.results().getFirst().filter().allowed()).isFalse();
        assertThatThrownBy(() -> DispatcherLab.evaluate(config, List.of("/a"), "/missing"))
                .isInstanceOf(FilterNotFoundException.class);
    }

    @Test
    void invalidRulesAreSkippedAndReported() {
        String config = """
                /filter {
                  /0001 { /type "deny" /url "*" }
                  /0002 { /type "allow" /extension '(html' }
                  /0003 { /url "/content/*" }
                  /0004 { /type "maybe" }
                  /0005 { /type "allow" /colour "blue" /path "/content/*" }
                  /0005 { /type "allow" /url { "x" } }
                  "stray"
                  $include "more-filters.any"
                }
                """;
        EvaluationReport report = DispatcherLab.evaluate(config, List.of("/content/a.html"), null);

        assertThat(report.ruleCount()).isEqualTo(2);
        assertThat(report.diagnostics())
                .extracting(Diagnostic::code, Diagnostic::line)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("INVALID_REGEX", 3),
                        org.assertj.core.groups.Tuple.tuple("MISSING_TYPE", 4),
                        org.assertj.core.groups.Tuple.tuple("INVALID_TYPE", 5),
                        org.assertj.core.groups.Tuple.tuple("UNKNOWN_PROPERTY", 6),
                        org.assertj.core.groups.Tuple.tuple("DUPLICATE_RULE_NAME", 7),
                        org.assertj.core.groups.Tuple.tuple("INVALID_VALUE", 7),
                        org.assertj.core.groups.Tuple.tuple("NOT_A_RULE", 8),
                        org.assertj.core.groups.Tuple.tuple("UNRESOLVED_INCLUDE", 9));
        assertThat(report.results().getFirst().filter().decidingRule()).isEqualTo("/0005");
    }

    @Test
    void emptyFilterIsReported() {
        EvaluationReport report = DispatcherLab.evaluate("/filter { }", List.of("/a"), null);

        assertThat(report.diagnostics()).extracting(Diagnostic::code).containsExactly("EMPTY_FILTER");
        assertThat(report.results().getFirst().filter().allowed()).isTrue();
    }

    @Test
    void missingFilterExplainsIncludes() {
        assertThatThrownBy(() -> DispatcherLab.evaluate("/farms { /publish { /filter \"x\" } }", List.of("/a"), null))
                .isInstanceOf(FilterNotFoundException.class)
                .hasMessageContaining("No /filter section");
        assertThatThrownBy(() -> DispatcherLab.evaluate("/farms { /publish { $include \"farm.any\" } }", List.of("/a"), null))
                .isInstanceOf(FilterNotFoundException.class)
                .hasMessageContaining("$include");
    }

    @Test
    void invalidRequestDoesNotFailTheWholeReport() {
        EvaluationReport report = DispatcherLab.evaluate(PUBLISH_FILTER, List.of("not a / request at all", "/content/a.html"), null);

        assertThat(report.results().get(0).error()).isNotBlank();
        assertThat(report.results().get(0).filter()).isNull();
        assertThat(report.results().get(1).filter().allowed()).isTrue();
    }

    @Test
    void catastrophicBacktrackingPatternRunsInLinearTime() {
        String config = "/filter { /0001 { /type \"deny\" /query '(a+)+$' } }";
        String request = "/x?" + "a".repeat(50_000) + "!";

        RequestOutcome outcome = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> evaluate(config, request));
        assertThat(outcome.filter().allowed()).isTrue();
    }

    private static RequestOutcome evaluate(String config, String request) {
        return DispatcherLab.evaluate(config, List.of(request), null).results().getFirst();
    }
}
