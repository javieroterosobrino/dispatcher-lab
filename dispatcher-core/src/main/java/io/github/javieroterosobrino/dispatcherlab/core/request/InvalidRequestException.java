package io.github.javieroterosobrino.dispatcherlab.core.request;

/** Thrown when a test request line cannot be parsed. */
public class InvalidRequestException extends IllegalArgumentException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
