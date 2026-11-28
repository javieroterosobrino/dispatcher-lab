package io.github.javieroterosobrino.dispatcherlab.core.filter;

import com.google.re2j.Pattern;
import com.google.re2j.PatternSyntaxException;

/**
 * A value pattern of a filter rule. Dispatcher treats double-quoted values as globs
 * ({@code *} = any sequence) and single-quoted values as regular expressions. Both must match the
 * whole value.
 *
 * <p>Regular expressions are compiled with RE2/J, which runs in linear time: a user-supplied
 * pattern such as {@code (a+)+$} cannot hang the service.
 */
public sealed interface ValuePattern permits ValuePattern.Glob, ValuePattern.Regex {

    /** The pattern exactly as written in the configuration. */
    String source();

    /** {@code glob} or {@code regex}. */
    String kind();

    boolean matches(String value);

    static Glob glob(String source) {
        return new Glob(source, Pattern.compile(globToRegex(source), Pattern.DOTALL));
    }

    /** @throws PatternSyntaxException if {@code source} is not a valid regular expression */
    static Regex regex(String source) {
        return new Regex(source, Pattern.compile(source, Pattern.DOTALL));
    }

    private static String globToRegex(String glob) {
        StringBuilder regex = new StringBuilder(glob.length() + 8);
        StringBuilder literal = new StringBuilder();
        for (char c : glob.toCharArray()) {
            if (c == '*' || c == '?') {
                if (!literal.isEmpty()) {
                    regex.append(Pattern.quote(literal.toString()));
                    literal.setLength(0);
                }
                regex.append(c == '*' ? ".*" : ".");
            } else {
                literal.append(c);
            }
        }
        if (!literal.isEmpty()) {
            regex.append(Pattern.quote(literal.toString()));
        }
        return regex.toString();
    }

    record Glob(String source, Pattern compiled) implements ValuePattern {
        @Override
        public String kind() {
            return "glob";
        }

        @Override
        public boolean matches(String value) {
            return compiled.matches(value);
        }
    }

    record Regex(String source, Pattern compiled) implements ValuePattern {
        @Override
        public String kind() {
            return "regex";
        }

        @Override
        public boolean matches(String value) {
            return compiled.matches(value);
        }
    }
}
