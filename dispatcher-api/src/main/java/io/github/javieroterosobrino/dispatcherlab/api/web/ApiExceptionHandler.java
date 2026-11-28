package io.github.javieroterosobrino.dispatcherlab.api.web;

import io.github.javieroterosobrino.dispatcherlab.core.any.AnyParseException;
import io.github.javieroterosobrino.dispatcherlab.core.filter.FilterNotFoundException;
import io.github.javieroterosobrino.dispatcherlab.core.i18n.Messages;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Locale;

/**
 * Maps domain errors to RFC 9457 problem details the UI can show next to the editor, in the
 * language requested through {@code Accept-Language} (Spanish or English).
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(AnyParseException.class)
    ProblemDetail syntaxError(AnyParseException e, Locale requested) {
        Locale locale = Messages.supported(requested);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.localizedMessage(locale));
        problem.setTitle(Messages.get(locale, "api.syntaxTitle"));
        problem.setProperty("line", e.line());
        problem.setProperty("column", e.column());
        return problem;
    }

    @ExceptionHandler(FilterNotFoundException.class)
    ProblemDetail noFilter(FilterNotFoundException e, Locale requested) {
        Locale locale = Messages.supported(requested);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.localizedMessage(locale));
        problem.setTitle(Messages.get(locale, "api.noFilterTitle"));
        return problem;
    }
}
