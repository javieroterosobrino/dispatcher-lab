package io.github.javieroterosobrino.dispatcherlab.core.any;

import io.github.javieroterosobrino.dispatcherlab.core.i18n.LocalizedException;
import io.github.javieroterosobrino.dispatcherlab.core.i18n.Messages;

import java.util.Locale;

/**
 * Syntax error in a {@code .any} file, with the 1-based position where it was detected.
 * {@link #getMessage()} is English and includes the position; {@link #localizedMessage(Locale)}
 * returns just the reason, since callers report the position separately.
 */
public class AnyParseException extends IllegalArgumentException implements LocalizedException {

    private final String key;
    private final Object[] args;
    private final int line;
    private final int column;

    public AnyParseException(int line, int column, String key, Object... args) {
        super(Messages.get(Locale.ENGLISH, key, args) + " (line " + line + ", column " + column + ")");
        this.key = key;
        this.args = args.clone();
        this.line = line;
        this.column = column;
    }

    @Override
    public String messageKey() {
        return key;
    }

    @Override
    public Object[] messageArgs() {
        return args.clone();
    }

    public int line() {
        return line;
    }

    public int column() {
        return column;
    }
}
