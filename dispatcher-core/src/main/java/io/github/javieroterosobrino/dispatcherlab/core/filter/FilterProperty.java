package io.github.javieroterosobrino.dispatcherlab.core.filter;

import io.github.javieroterosobrino.dispatcherlab.core.request.DispatcherRequest;

import java.util.Arrays;
import java.util.Optional;
import java.util.function.Function;

/** The request elements a {@code /filter} rule can constrain, and how to read each from a request. */
public enum FilterProperty {
    GLOB("/glob", DispatcherRequest::requestLine),
    METHOD("/method", DispatcherRequest::method),
    URL("/url", DispatcherRequest::url),
    QUERY("/query", DispatcherRequest::query),
    PROTOCOL("/protocol", DispatcherRequest::protocol),
    PATH("/path", DispatcherRequest::path),
    SELECTORS("/selectors", DispatcherRequest::selectorString),
    EXTENSION("/extension", DispatcherRequest::extension),
    SUFFIX("/suffix", DispatcherRequest::suffix);

    private final String key;
    private final Function<DispatcherRequest, String> extractor;

    FilterProperty(String key, Function<DispatcherRequest, String> extractor) {
        this.key = key;
        this.extractor = extractor;
    }

    /** The property as written in the configuration, e.g. {@code /extension}. */
    public String key() {
        return key;
    }

    public String valueOf(DispatcherRequest request) {
        return extractor.apply(request);
    }

    public static Optional<FilterProperty> fromKey(String key) {
        return Arrays.stream(values()).filter(p -> p.key.equals(key)).findFirst();
    }
}
