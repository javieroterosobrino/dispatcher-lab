package io.github.javieroterosobrino.dispatcherlab.api.web;

import io.github.javieroterosobrino.dispatcherlab.core.any.AnyParseException;
import io.github.javieroterosobrino.dispatcherlab.core.filter.FilterNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Maps domain errors to RFC 9457 problem details the UI can show next to the editor. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(AnyParseException.class)
    ProblemDetail syntaxError(AnyParseException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
        problem.setTitle("Configuration syntax error");
        problem.setProperty("line", e.line());
        problem.setProperty("column", e.column());
        return problem;
    }

    @ExceptionHandler(FilterNotFoundException.class)
    ProblemDetail noFilter(FilterNotFoundException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
        problem.setTitle("No filter rules");
        return problem;
    }
}
