package com.example.contacts.contact;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The JSON body clients send to create or update a contact.
 *
 * <p>Bean Validation annotations reject bad input before it reaches the
 * service; Spring returns HTTP 400 with one message per invalid field.
 *
 * <p>The compact constructor runs first, while JSON is turned into this
 * record, and trims every field. So {@code " ada@example.com "} is checked as
 * {@code "ada@example.com"} and is not rejected for a stray space.
 */
public record ContactRequest(
        @NotBlank(message = "First name is required")
        @Size(max = 50, message = "First name must be at most 50 characters")
        String firstName,

        @NotBlank(message = "Last name is required")
        @Size(max = 50, message = "Last name must be at most 50 characters")
        String lastName,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid address, like name@example.com")
        @Size(max = 120, message = "Email must be at most 120 characters")
        String email,

        @NotBlank(message = "Phone is required")
        @Pattern(regexp = "^\\+?[0-9 ().-]{7,25}$",
                 message = "Phone may contain digits, spaces, ( ) . - and a leading +")
        String phone) {

    public ContactRequest {
        firstName = trim(firstName);
        lastName = trim(lastName);
        email = trim(email);
        phone = trim(phone);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
