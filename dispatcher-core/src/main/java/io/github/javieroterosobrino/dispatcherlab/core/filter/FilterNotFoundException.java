package io.github.javieroterosobrino.dispatcherlab.core.filter;

import io.github.javieroterosobrino.dispatcherlab.core.i18n.LocalizedException;
import io.github.javieroterosobrino.dispatcherlab.core.i18n.Messages;

import java.util.Locale;

/** The configuration contains no {@code /filter} rules that could be evaluated. */
public class FilterNotFoundException extends IllegalArgumentException implements LocalizedException {

    private final String key;
    private final Object[] args;

    public FilterNotFoundException(String key, Object... args) {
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
