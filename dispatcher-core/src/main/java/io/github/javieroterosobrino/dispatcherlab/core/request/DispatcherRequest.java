package io.github.javieroterosobrino.dispatcherlab.core.request;

import java.util.List;

/**
 * An HTTP request decomposed the way Dispatcher sees it when evaluating {@code /filter} rules.
 *
 * <p>For {@code GET /content/site/en.model.json/suffix/a?x=1 HTTP/1.1}:
 * <ul>
 *   <li>{@code url} = {@code /content/site/en.model.json/suffix/a} (no query)</li>
 *   <li>{@code path} = {@code /content/site/en}</li>
 *   <li>{@code selectors} = {@code [model]}</li>
 *   <li>{@code extension} = {@code json}</li>
 *   <li>{@code suffix} = {@code /suffix/a}</li>
 *   <li>{@code query} = {@code x=1}</li>
 * </ul>
 * Absent parts are empty strings / empty lists, never {@code null}.
 *
 * @param raw         the input exactly as the user typed it (trimmed)
 * @param method      HTTP method, upper case
 * @param url         request URI without query string or fragment
 * @param path        resource path (everything before the first selector/extension dot)
 * @param selectors   selectors in order
 * @param extension   extension, or empty
 * @param suffix      suffix starting with {@code /}, or empty
 * @param query       query string without the leading {@code ?}, or empty
 * @param protocol    protocol, e.g. {@code HTTP/1.1}
 */
public record DispatcherRequest(
        String raw,
        String method,
        String url,
        String path,
        List<String> selectors,
        String extension,
        String suffix,
        String query,
        String protocol) {

    public DispatcherRequest {
        selectors = List.copyOf(selectors);
    }

    /** Selectors joined with dots ({@code a.b}), the value {@code /selectors} rules are matched against. */
    public String selectorString() {
        return String.join(".", selectors);
    }

    /** The first line of the HTTP request, the value {@code /glob} rules are matched against. */
    public String requestLine() {
        String uri = query.isEmpty() ? url : url + "?" + query;
        return method + " " + uri + " " + protocol;
    }
}
