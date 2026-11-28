package io.github.javieroterosobrino.dispatcherlab.core.request;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Parses a test request typed by the user into a {@link DispatcherRequest}.
 *
 * <p>Accepted forms (method defaults to {@code GET}, protocol to {@code HTTP/1.1}):
 * <pre>
 * /content/site/en.html
 * POST /content/site/en/_jcr_content.form.html
 * GET /content/site/en.model.json?x=1 HTTP/1.1
 * https://www.example.com/content/site/en.html
 * </pre>
 *
 * <p>Sling decomposition follows the same purely syntactic rule Dispatcher uses (it cannot look
 * at the repository): the first {@code .} in the URI starts the selectors/extension block, and the
 * first {@code /} after it starts the suffix.
 */
public final class RequestParser {

    private static final Pattern METHOD = Pattern.compile("[A-Z]+");
    private static final Pattern PROTOCOL = Pattern.compile("HTTP/\\d(\\.\\d)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern ABSOLUTE_URL = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://[^/?#]*");

    private RequestParser() {
    }

    public static DispatcherRequest parse(String input) {
        if (input == null || input.isBlank()) {
            throw new InvalidRequestException("Request is empty");
        }
        String raw = input.strip();
        String[] tokens = raw.split("\\s+");
        if (tokens.length > 3) {
            throw new InvalidRequestException("Expected '[METHOD] URI [PROTOCOL]' but got " + tokens.length + " tokens");
        }

        String method = "GET";
        String protocol = "HTTP/1.1";
        int uriIndex = 0;

        if (tokens.length >= 2) {
            String candidate = tokens[0].toUpperCase(Locale.ROOT);
            if (!METHOD.matcher(candidate).matches()) {
                throw new InvalidRequestException("Invalid HTTP method: " + tokens[0]);
            }
            method = candidate;
            uriIndex = 1;
        }
        if (tokens.length == 3) {
            if (!PROTOCOL.matcher(tokens[2]).matches()) {
                throw new InvalidRequestException("Invalid protocol: " + tokens[2]);
            }
            protocol = tokens[2].toUpperCase(Locale.ROOT);
        }

        String uri = ABSOLUTE_URL.matcher(tokens[uriIndex]).replaceFirst("");
        if (uri.isEmpty()) {
            uri = "/";
        }
        if (!uri.startsWith("/")) {
            throw new InvalidRequestException("URI must start with '/' or be an absolute URL: " + tokens[uriIndex]);
        }

        int hash = uri.indexOf('#');
        if (hash >= 0) {
            uri = uri.substring(0, hash);
        }
        String query = "";
        int questionMark = uri.indexOf('?');
        if (questionMark >= 0) {
            query = uri.substring(questionMark + 1);
            uri = uri.substring(0, questionMark);
        }

        return decompose(raw, method, uri, query, protocol);
    }

    private static DispatcherRequest decompose(String raw, String method, String url, String query, String protocol) {
        int firstDot = url.indexOf('.');
        if (firstDot < 0) {
            return new DispatcherRequest(raw, method, url, url, List.of(), "", "", query, protocol);
        }

        String path = url.substring(0, firstDot);
        String rest = url.substring(firstDot + 1);

        String suffix = "";
        int slash = rest.indexOf('/');
        if (slash >= 0) {
            suffix = rest.substring(slash);
            rest = rest.substring(0, slash);
        }

        List<String> parts = new ArrayList<>(List.of(rest.split("\\.", -1)));
        String extension = parts.removeLast();
        List<String> selectors = parts.stream().filter(s -> !s.isEmpty()).toList();

        return new DispatcherRequest(raw, method, url, path, selectors, extension, suffix, query, protocol);
    }
}
