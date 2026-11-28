package io.github.javieroterosobrino.dispatcherlab.core.i18n;

import java.util.Locale;
import java.util.Map;

import static java.util.Map.entry;

/**
 * User-facing messages in English (default) and Spanish.
 *
 * <p>Kept in code rather than in {@code ResourceBundle} files so the GraalVM native image needs no
 * extra resource configuration. Patterns use {@link String#format} placeholders.
 */
public final class Messages {

    private static final Map<String, String> EN = Map.ofEntries(
            // .any parser
            entry("parse.empty", "Configuration is empty"),
            entry("parse.unexpected", "Unexpected '%s'"),
            entry("parse.unclosedBrace", "Unclosed '{' opened on line %d"),
            entry("parse.strayBrace", "Unexpected '}' without matching '{'"),
            entry("parse.missingValue", "Missing value for %s"),
            entry("parse.missingValueProperty", "Missing value for %s (found another property instead)"),
            entry("parse.includeName", "$include must be followed by a quoted file name"),
            entry("parse.tooDeep", "Nesting deeper than %d levels"),
            entry("parse.propertyName", "Property name expected after '/'"),
            entry("parse.unterminatedString", "Unterminated string"),
            entry("parse.unterminatedVariable", "Unterminated variable reference"),
            // locating the filter
            entry("filter.notFoundIncludes", "No /filter rules found. The configuration uses $include, which cannot be resolved here: paste the contents of the included filter file instead."),
            entry("filter.notFound", "No /filter section or filter rules found in the configuration."),
            entry("filter.farmWithoutFilter", "Farm %s has no /filter section."),
            // diagnostics
            entry("diag.multipleFarms", "%d farms with a /filter section found; evaluating %s."),
            entry("diag.emptyFilter", "The filter has no usable rules, so Dispatcher lets every request through."),
            entry("diag.unresolvedInclude", "$include %s cannot be resolved here; paste the included rules instead."),
            entry("diag.notARule", "Ignored %s: filter rules look like /0001 { /type \"deny\" ... }."),
            entry("diag.duplicateRuleName", "Rule name %s is used more than once."),
            entry("diag.notAProperty", "Rule %s: ignored anonymous value %s."),
            entry("diag.invalidValue", "Rule %s: %s must be a single value, not a block. Rule ignored."),
            entry("diag.invalidType", "Rule %s: /type must be \"allow\" or \"deny\", not \"%s\". Rule ignored."),
            entry("diag.unknownProperty", "Rule %s: unknown property %s is ignored. Valid properties: /type, /glob, /method, /url, /query, /protocol, /path, /selectors, /extension, /suffix."),
            entry("diag.deprecatedGlob", "Rule %s: /glob matches the raw request line and is discouraged; prefer /method, /url, /path, /extension..."),
            entry("diag.duplicateProperty", "Rule %s: %s is set twice; the last value is used."),
            entry("diag.invalidRegex", "Rule %s: invalid regular expression '%s' (%s). Rule ignored."),
            entry("diag.missingType", "Rule %s has no /type \"allow\" or \"deny\". Rule ignored."),
            entry("word.block", "block"),
            // test requests
            entry("request.empty", "Request is empty"),
            entry("request.tokens", "Expected '[METHOD] URI [PROTOCOL]' but got %d tokens"),
            entry("request.method", "Invalid HTTP method: %s"),
            entry("request.protocol", "Invalid protocol: %s"),
            entry("request.uri", "URI must start with '/' or be an absolute URL: %s"),
            // REST layer
            entry("api.syntaxTitle", "Configuration syntax error"),
            entry("api.noFilterTitle", "No filter rules"),
            entry("api.tooLarge", "Request body exceeds %d bytes."),
            entry("api.rateLimited", "Too many requests, try again in %d s."));

    private static final Map<String, String> ES = Map.ofEntries(
            entry("parse.empty", "La configuración está vacía"),
            entry("parse.unexpected", "Carácter inesperado '%s'"),
            entry("parse.unclosedBrace", "Falta cerrar la '{' abierta en la línea %d"),
            entry("parse.strayBrace", "'}' sin su '{' correspondiente"),
            entry("parse.missingValue", "Falta el valor de %s"),
            entry("parse.missingValueProperty", "Falta el valor de %s (se ha encontrado otra propiedad en su lugar)"),
            entry("parse.includeName", "$include debe ir seguido del nombre de un fichero entre comillas"),
            entry("parse.tooDeep", "Más de %d niveles de anidación"),
            entry("parse.propertyName", "Se esperaba el nombre de una propiedad después de '/'"),
            entry("parse.unterminatedString", "Cadena sin cerrar"),
            entry("parse.unterminatedVariable", "Referencia a variable sin cerrar"),
            entry("filter.notFoundIncludes", "No se han encontrado reglas /filter. La configuración usa $include, que aquí no se puede resolver: pega el contenido del fichero de filtros incluido."),
            entry("filter.notFound", "No se ha encontrado ninguna sección /filter ni reglas de filtro en la configuración."),
            entry("filter.farmWithoutFilter", "La farm %s no tiene sección /filter."),
            entry("diag.multipleFarms", "Se han encontrado %d farms con sección /filter; se evalúa %s."),
            entry("diag.emptyFilter", "El filtro no tiene reglas válidas, así que Dispatcher deja pasar todas las peticiones."),
            entry("diag.unresolvedInclude", "$include %s no se puede resolver aquí; pega las reglas incluidas."),
            entry("diag.notARule", "Se ignora %s: las reglas de filtro tienen la forma /0001 { /type \"deny\" ... }."),
            entry("diag.duplicateRuleName", "El nombre de regla %s se usa más de una vez."),
            entry("diag.notAProperty", "Regla %s: se ignora el valor anónimo %s."),
            entry("diag.invalidValue", "Regla %s: %s debe ser un único valor, no un bloque. Regla ignorada."),
            entry("diag.invalidType", "Regla %s: /type debe ser \"allow\" o \"deny\", no \"%s\". Regla ignorada."),
            entry("diag.unknownProperty", "Regla %s: la propiedad desconocida %s se ignora. Propiedades válidas: /type, /glob, /method, /url, /query, /protocol, /path, /selectors, /extension, /suffix."),
            entry("diag.deprecatedGlob", "Regla %s: /glob compara la línea de petición completa y está desaconsejado; usa mejor /method, /url, /path, /extension..."),
            entry("diag.duplicateProperty", "Regla %s: %s aparece dos veces; se usa el último valor."),
            entry("diag.invalidRegex", "Regla %s: expresión regular no válida '%s' (%s). Regla ignorada."),
            entry("diag.missingType", "La regla %s no tiene /type \"allow\" o \"deny\". Regla ignorada."),
            entry("word.block", "bloque"),
            entry("request.empty", "La petición está vacía"),
            entry("request.tokens", "Se esperaba '[MÉTODO] URI [PROTOCOLO]' pero hay %d partes"),
            entry("request.method", "Método HTTP no válido: %s"),
            entry("request.protocol", "Protocolo no válido: %s"),
            entry("request.uri", "La URI debe empezar por '/' o ser una URL absoluta: %s"),
            entry("api.syntaxTitle", "Error de sintaxis en la configuración"),
            entry("api.noFilterTitle", "Sin reglas de filtro"),
            entry("api.tooLarge", "El cuerpo de la petición supera los %d bytes."),
            entry("api.rateLimited", "Demasiadas peticiones; vuelve a intentarlo en %d s."));

    private Messages() {
    }

    /** Spanish when the locale's language is Spanish, English otherwise. */
    public static Locale supported(Locale locale) {
        return isSpanish(locale) ? Locale.forLanguageTag("es") : Locale.ENGLISH;
    }

    public static String get(Locale locale, String key, Object... args) {
        String pattern = (isSpanish(locale) ? ES : EN).get(key);
        if (pattern == null) {
            throw new IllegalArgumentException("Unknown message key: " + key);
        }
        return args.length == 0 ? pattern : String.format(Locale.ROOT, pattern, args);
    }

    static Map<String, String> english() {
        return EN;
    }

    static Map<String, String> spanish() {
        return ES;
    }

    private static boolean isSpanish(Locale locale) {
        return locale != null && "es".equals(locale.getLanguage());
    }
}
