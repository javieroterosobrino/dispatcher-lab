package io.github.javieroterosobrino.dispatcherlab.core.request;

import io.github.javieroterosobrino.dispatcherlab.core.i18n.LocalizedException;
import io.github.javieroterosobrino.dispatcherlab.core.i18n.Messages;

import java.util.Locale;

/** Thrown when a test request line cannot be parsed. */
public class InvalidRequestException extends IllegalArgumentException implements LocalizedException {

    private final String key;
    private final Object[] args;

    public InvalidRequestException(String key, Object... args) {
        super(Messages.get(Locale.ENGLISH, key, args));
        this.key = key;
        this.args = args.clone();
    }

    @Override
    public String messageKey() {
        return key;
    }

    @Override
    public Object[] messageArgs() {
        return args.clone();
    }
}
