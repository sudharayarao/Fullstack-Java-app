package com.example.contacts.error;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns exceptions into clean JSON error responses (RFC 9457 "Problem
 * Details"), so the UI always gets the same error shape:
 *
 * <pre>
 * { "status": 400, "title": "Validation failed", "detail": "...",
 *   "errors": { "email": "Email is required" } }
 * </pre>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail onValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(fe -> errors.putIfAbsent(fe.getField(), fe.getDefaultMessage()));
        return problem(HttpStatus.BAD_REQUEST, "Validation failed",
                "One or more fields are invalid", errors);
    }

    @ExceptionHandler(InvalidContactException.class)
    ProblemDetail onInvalid(InvalidContactException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Validation failed", ex.getMessage(),
                Map.of(ex.getField(), ex.getMessage()));
    }

    @ExceptionHandler(ContactNotFoundException.class)
    ProblemDetail onNotFound(ContactNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Contact not found", ex.getMessage(), null);
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ProblemDetail onDuplicate(DuplicateEmailException ex) {
        return problem(HttpStatus.CONFLICT, "Duplicate email", ex.getMessage(),
                Map.of("email", ex.getMessage()));
    }

    /** Safety net: two requests raced past the service check and hit the UNIQUE index. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail onConstraint(DataIntegrityViolationException ex) {
        return problem(HttpStatus.CONFLICT, "Duplicate email",
                "A contact with this email already exists",
                Map.of("email", "A contact with this email already exists"));
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail,
                                         Map<String, String> errors) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        if (errors != null) {
            pd.setProperty("errors", errors);
        }
        return pd;
    }
}
