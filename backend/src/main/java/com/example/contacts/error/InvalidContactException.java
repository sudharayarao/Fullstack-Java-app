package com.example.contacts.error;

/** A business rule failed for one field. Mapped to HTTP 400. */
public class InvalidContactException extends RuntimeException {
    private final String field;

    public InvalidContactException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
