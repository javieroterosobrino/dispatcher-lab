package io.github.javieroterosobrino.dispatcherlab.core.any;

import java.util.List;
import java.util.Optional;

/**
 * A node of a parsed Dispatcher {@code .any} file: either a {@link Block} ({@code { ... }}) or a
 * {@link Scalar} ({@code "text"}, {@code 'regex'} or a bare word).
 */
public sealed interface AnyNode permits AnyNode.Block, AnyNode.Scalar {

    /** 1-based line where the node starts. */
    int line();

    /** How a scalar was written. Dispatcher gives single-quoted values regex semantics. */
    enum Quote { DOUBLE, SINGLE, NONE }

    record Scalar(String value, Quote quote, int line) implements AnyNode {
        public boolean isRegex() {
            return quote == Quote.SINGLE;
        }
    }

    record Block(List<Entry> entries, int line) implements AnyNode {

        public Block {
            entries = List.copyOf(entries);
        }

        /** First entry with the given name (including the leading slash, e.g. {@code /type}). */
        public Optional<Entry> get(String name) {
            return entries.stream().filter(e -> name.equals(e.name())).findFirst();
        }
    }

    /**
     * A {@code /name value} pair. {@code name} is {@code null} for anonymous values (e.g. the
     * header names listed inside {@code /headers { "Cache-Control" }}) and {@code $include} for
     * include directives.
     */
    record Entry(String name, AnyNode value, int line) {
    }
}
