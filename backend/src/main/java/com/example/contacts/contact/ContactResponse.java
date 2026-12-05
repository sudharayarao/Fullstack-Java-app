package com.example.contacts.contact;

import java.time.Instant;

/** The JSON the API sends back. A record is an immutable data carrier. */
public record ContactResponse(
        Long id,
        String firstName,
        String lastName,
        String fullName,
        String email,
        String phone,
        Instant createdAt,
        Instant updatedAt) {

    static ContactResponse from(Contact c) {
        return new ContactResponse(
                c.getId(),
                c.getFirstName(),
                c.getLastName(),
                c.getFirstName() + " " + c.getLastName(),
                c.getEmail(),
                c.getPhone(),
                c.getCreatedAt(),
                c.getUpdatedAt());
    }
}
