package com.example.contacts.error;

/** Thrown when an id does not exist. Mapped to HTTP 404. */
public class ContactNotFoundException extends RuntimeException {
    public ContactNotFoundException(long id) {
        super("Contact " + id + " was not found");
    }
}
