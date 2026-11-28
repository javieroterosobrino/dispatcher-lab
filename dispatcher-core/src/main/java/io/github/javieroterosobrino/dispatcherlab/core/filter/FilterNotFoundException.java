package io.github.javieroterosobrino.dispatcherlab.core.filter;

/** The configuration contains no {@code /filter} rules that could be evaluated. */
public class FilterNotFoundException extends IllegalArgumentException {

    public FilterNotFoundException(String message) {
        super(message);
    }
}
