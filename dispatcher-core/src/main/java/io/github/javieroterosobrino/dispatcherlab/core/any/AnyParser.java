package io.github.javieroterosobrino.dispatcherlab.core.any;

import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Block;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Entry;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Quote;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Scalar;

import java.util.ArrayList;
import java.util.List;

/**
 * Recursive-descent parser for the Dispatcher {@code .any} configuration format.
 *
 * <pre>
 * document := entry* EOF
 * block    := '{' entry* '}'
 * entry    := NAME value        -- /type "allow"
 *           | '$include' STRING -- $include "filters.any"
 *           | value             -- anonymous value, e.g. "Cache-Control"
 * value    := block | STRING | WORD
 * </pre>
 * {@code #} starts a comment that runs to the end of the line. Quoted strings keep their content
 * verbatim (backslashes included) so that regular expressions survive unchanged.
 *
 * <p>The whole document is returned as a top-level {@link Block}.
 */
public final class AnyParser {

    /** Guards against pathological inputs such as {@code {{{{{{...}}}}}}}. */
    static final int MAX_DEPTH = 32;

    private final String src;
    private int pos;
    private int line = 1;
    private int lineStart;
    private int depth;

    private AnyParser(String src) {
        this.src = src;
    }

    public static Block parse(String source) {
        if (source == null) {
            throw new AnyParseException("Configuration is empty", 1, 1);
        }
        AnyParser parser = new AnyParser(source);
        Block document = parser.entries(1, false);
        parser.skipTrivia();
        if (!parser.atEnd()) {
            throw parser.error("Unexpected '" + parser.peek() + "'");
        }
        return document;
    }

    private Block entries(int startLine, boolean insideBraces) {
        List<Entry> entries = new ArrayList<>();
        while (true) {
            skipTrivia();
            if (atEnd()) {
                if (insideBraces) {
                    throw error("Unclosed '{' opened on line " + startLine);
                }
                return new Block(entries, startLine);
            }
            char c = peek();
            if (c == '}') {
                if (!insideBraces) {
                    throw error("Unexpected '}' without matching '{'");
                }
                return new Block(entries, startLine);
            }
            int entryLine = line;
            if (c == '/') {
                String name = name();
                skipTrivia();
                if (atEnd() || peek() == '}') {
                    throw error("Missing value for " + name);
                }
                if (peek() == '/') {
                    throw error("Missing value for " + name + " (found another property instead)");
                }
                entries.add(new Entry(name, value(), entryLine));
            } else if (src.startsWith("$include", pos)) {
                advance("$include".length());
                skipTrivia();
                if (atEnd() || (peek() != '"' && peek() != '\'')) {
                    throw error("$include must be followed by a quoted file name");
                }
                entries.add(new Entry("$include", value(), entryLine));
            } else {
                entries.add(new Entry(null, value(), entryLine));
            }
        }
    }

    private AnyNode value() {
        char c = peek();
        int valueLine = line;
        return switch (c) {
            case '{' -> {
                if (++depth > MAX_DEPTH) {
                    throw error("Nesting deeper than " + MAX_DEPTH + " levels");
                }
                advance(1);
                Block block = entries(valueLine, true);
                advance(1); // consume '}'
                depth--;
                yield block;
            }
            case '"' -> new Scalar(quoted('"'), Quote.DOUBLE, valueLine);
            case '\'' -> new Scalar(quoted('\''), Quote.SINGLE, valueLine);
            default -> new Scalar(word(), Quote.NONE, valueLine);
        };
    }

    private String name() {
        int start = pos;
        advance(1); // '/'
        while (!atEnd() && !isDelimiter(peek())) {
            advance(1);
        }
        if (pos - start == 1) {
            throw error("Property name expected after '/'");
        }
        return src.substring(start, pos);
    }

    private String quoted(char quote) {
        int openLine = line;
        int openColumn = column();
        advance(1);
        StringBuilder sb = new StringBuilder();
        while (!atEnd()) {
            char c = peek();
            if (c == quote) {
                advance(1);
                return sb.toString();
            }
            if (c == '\\' && pos + 1 < src.length() && src.charAt(pos + 1) != '\n') {
                sb.append(c).append(src.charAt(pos + 1));
                advance(2);
                continue;
            }
            if (c == '\n') {
                newLine();
            } else {
                advance(1);
            }
            sb.append(c);
        }
        throw new AnyParseException("Unterminated string", openLine, openColumn);
    }

    private String word() {
        int start = pos;
        while (!atEnd() && !isDelimiter(peek())) {
            if (src.startsWith("${", pos)) {
                // Environment variable reference such as ${DOCROOT}: braces belong to the word.
                int close = src.indexOf('}', pos);
                if (close < 0 || src.substring(pos, close).contains("\n")) {
                    throw error("Unterminated variable reference");
                }
                advance(close - pos + 1);
                continue;
            }
            advance(1);
        }
        if (pos == start) {
            throw error("Unexpected '" + peek() + "'");
        }
        return src.substring(start, pos);
    }

    private void skipTrivia() {
        while (!atEnd()) {
            char c = peek();
            if (c == '\n') {
                newLine();
            } else if (Character.isWhitespace(c)) {
                advance(1);
            } else if (c == '#') {
                while (!atEnd() && peek() != '\n') {
                    advance(1);
                }
            } else {
                return;
            }
        }
    }

    private static boolean isDelimiter(char c) {
        return Character.isWhitespace(c) || c == '{' || c == '}' || c == '"' || c == '\'' || c == '#';
    }

    private void newLine() {
        pos++;
        line++;
        lineStart = pos;
    }

    private void advance(int n) {
        pos += n;
    }

    private char peek() {
        return src.charAt(pos);
    }

    private boolean atEnd() {
        return pos >= src.length();
    }

    private int column() {
        return pos - lineStart + 1;
    }

    private AnyParseException error(String message) {
        return new AnyParseException(message, line, column());
    }
}
