package io.github.javieroterosobrino.dispatcherlab.core.i18n;

import java.util.Locale;

/**
 * An exception whose user-facing text can be rendered in any supported language.
 * {@link Throwable#getMessage()} stays in English for logs.
 */
public interface LocalizedException {

    String messageKey();

    Object[] messageArgs();

    default String localizedMessage(Locale locale) {
        return Messages.get(locale, messageKey(), messageArgs());
    }
}
