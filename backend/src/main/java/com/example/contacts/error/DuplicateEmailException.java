package com.example.contacts.error;

/** Thrown when another contact already uses the email. Mapped to HTTP 409. */
public class DuplicateEmailException extends RuntimeException {
    public DuplicateEmailException(String email) {
        super("A contact with email " + email + " already exists");
    }
}
