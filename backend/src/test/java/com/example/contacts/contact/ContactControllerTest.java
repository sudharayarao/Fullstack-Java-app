package com.example.contacts.contact;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.contacts.error.ContactNotFoundException;
import com.example.contacts.error.DuplicateEmailException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Web-layer slice test: starts only Spring MVC (controller, JSON, validation,
 * exception handler), with the service replaced by a mock. It checks the
 * HTTP contract: URLs, status codes and JSON shapes.
 */
@WebMvcTest(ContactController.class)
class ContactControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ContactService service;

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private static ContactResponse ada() {
        return new ContactResponse(1L, "Ada", "Lovelace", "Ada Lovelace",
                "ada@example.com", "+14155550101", NOW, NOW);
    }

    @Test
    @DisplayName("GET /api/contacts returns the list as JSON")
    void listReturnsContacts() throws Exception {
        when(service.list(null)).thenReturn(List.of(ada()));

        mvc.perform(get("/api/contacts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].fullName").value("Ada Lovelace"));
    }

    @Test
    @DisplayName("POST /api/contacts returns 201 Created with a Location header")
    void createReturns201() throws Exception {
        when(service.create(any())).thenReturn(ada());

        mvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Ada","lastName":"Lovelace",
                                 "email":"ada@example.com","phone":"415-555-0101"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/contacts/1"))
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    @DisplayName("POST with blank and malformed fields returns 400 with one message per field")
    void createValidatesInput() throws Exception {
        mvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"","lastName":"Lovelace",
                                 "email":"not-an-email","phone":"call me"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.firstName").value("First name is required"))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.phone").exists());
        verifyNoInteractions(service); // bad input never reaches the business layer
    }

    @Test
    @DisplayName("Spaces around an email are trimmed before validation, not rejected")
    void emailWithSurroundingSpacesIsAccepted() throws Exception {
        when(service.create(any())).thenReturn(ada());

        mvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":" Ada ","lastName":"Lovelace",
                                 "email":"  Ada@Example.com  ","phone":" 415-555-0101 "}
                                """))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("A duplicate email is reported as 409 Conflict")
    void duplicateEmailIs409() throws Exception {
        when(service.create(any())).thenThrow(new DuplicateEmailException("ada@example.com"));

        mvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Ada","lastName":"Lovelace",
                                 "email":"ada@example.com","phone":"415-555-0101"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    @DisplayName("Unknown ids return 404 for GET and DELETE")
    void unknownIdIs404() throws Exception {
        when(service.get(42L)).thenThrow(new ContactNotFoundException(42L));
        doThrow(new ContactNotFoundException(42L)).when(service).delete(42L);

        mvc.perform(get("/api/contacts/42"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Contact 42 was not found"));
        mvc.perform(delete("/api/contacts/42")).andExpect(status().isNotFound());
    }
}
