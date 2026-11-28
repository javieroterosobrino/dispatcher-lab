package io.github.javieroterosobrino.dispatcherlab.core.any;

/** Syntax error in a {@code .any} file, with the 1-based position where it was detected. */
public class AnyParseException extends IllegalArgumentException {

    private final int line;
    private final int column;

    public AnyParseException(String message, int line, int column) {
        super(message + " (line " + line + ", column " + column + ")");
        this.line = line;
        this.column = column;
    }

    public int line() {
        return line;
    }

    public int column() {
        return column;
    }
}
