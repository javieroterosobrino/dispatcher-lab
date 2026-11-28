package io.github.javieroterosobrino.dispatcherlab.core.i18n;

import io.github.javieroterosobrino.dispatcherlab.core.Diagnostic;
import io.github.javieroterosobrino.dispatcherlab.core.DispatcherLab;
import io.github.javieroterosobrino.dispatcherlab.core.DispatcherLab.EvaluationReport;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyParseException;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyParser;
import io.github.javieroterosobrino.dispatcherlab.core.filter.FilterNotFoundException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class MessagesTest {

    private static final Locale ES = Locale.forLanguageTag("es-ES");
    private static final Pattern PLACEHOLDER = Pattern.compile("%[sd]");

    @Test
    void bothLanguagesDefineTheSameKeysAndPlaceholders() {
        assertThat(Messages.spanish().keySet()).isEqualTo(Messages.english().keySet());
        Messages.english().forEach((key, en) ->
                assertThat(placeholders(Messages.spanish().get(key))).as(key).isEqualTo(placeholders(en)));
    }

    @Test
    void anySpanishVariantIsSpanishAndEverythingElseEnglish() {
        assertThat(Messages.supported(Locale.forLanguageTag("es-MX")).getLanguage()).isEqualTo("es");
        assertThat(Messages.supported(Locale.GERMAN)).isEqualTo(Locale.ENGLISH);
        assertThat(Messages.supported(null)).isEqualTo(Locale.ENGLISH);
    }

    @Test
    void unknownKeyFailsLoudly() {
        assertThatThrownBy(() -> Messages.get(Locale.ENGLISH, "nope")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void diagnosticsAndRequestErrorsInSpanish() {
        String config = """
                /filter {
                  /0001 { /type "deny" /url "*" }
                  /0002 { /type "allow" /extension '(html' }
                  /0003 { /url "/content/*" }
                }
                """;
        EvaluationReport report = DispatcherLab.evaluate(config, List.of("GET", "/content/a.html"), null, ES);

        assertThat(report.diagnostics()).extracting(Diagnostic::message).containsExactly(
                "Regla /0002: expresión regular no válida '(html' (missing closing )). Regla ignorada.",
                "La regla /0003 no tiene /type \"allow\" o \"deny\". Regla ignorada.");
        assertThat(report.results().getFirst().error()).isEqualTo("La URI debe empezar por '/' o ser una URL absoluta: GET");
    }

    @Test
    void exceptionsRenderInAnyLanguageButLogInEnglish() {
        AnyParseException parse = catchThrowableOfType(AnyParseException.class, () -> AnyParser.parse("/filter {"));
        assertThat(parse.getMessage()).isEqualTo("Unclosed '{' opened on line 1 (line 1, column 10)");
        assertThat(parse.localizedMessage(ES)).isEqualTo("Falta cerrar la '{' abierta en la línea 1");

        FilterNotFoundException missing = catchThrowableOfType(FilterNotFoundException.class,
                () -> DispatcherLab.evaluate("/farms { }", List.of("/a"), null, ES));
        assertThat(missing.localizedMessage(ES)).startsWith("No se ha encontrado ninguna sección /filter");
    }

    private static List<String> placeholders(String pattern) {
        Matcher m = PLACEHOLDER.matcher(pattern);
        return m.results().map(r -> r.group()).toList();
    }
}
