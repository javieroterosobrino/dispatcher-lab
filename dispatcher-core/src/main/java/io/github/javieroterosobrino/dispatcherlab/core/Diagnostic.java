package io.github.javieroterosobrino.dispatcherlab.core;

/**
 * Something worth telling the user about their configuration that is not a hard syntax error.
 *
 * @param severity how serious it is
 * @param code     stable machine-readable identifier, e.g. {@code INVALID_REGEX}
 * @param message  human-readable explanation
 * @param line     1-based line in the configuration, or 0 when not tied to a line
 */
public record Diagnostic(Severity severity, String code, String message, int line) {

    public enum Severity { INFO, WARNING, ERROR }

    public static Diagnostic info(String code, String message, int line) {
        return new Diagnostic(Severity.INFO, code, message, line);
    }

    public static Diagnostic warning(String code, String message, int line) {
        return new Diagnostic(Severity.WARNING, code, message, line);
    }

    public static Diagnostic error(String code, String message, int line) {
        return new Diagnostic(Severity.ERROR, code, message, line);
    }
}
