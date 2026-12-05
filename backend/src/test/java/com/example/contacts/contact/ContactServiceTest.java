package com.example.contacts.contact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.contacts.error.ContactNotFoundException;
import com.example.contacts.error.DuplicateEmailException;
import com.example.contacts.error.InvalidContactException;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pure unit tests for the business rules. No Spring, no database:
 * the repository is a Mockito mock, so each test runs in milliseconds.
 */
@ExtendWith(MockitoExtension.class)
class ContactServiceTest {

    @Mock
    ContactRepository repository;

    @InjectMocks
    ContactService service;

    private static Contact saved(long id, String first, String last, String email, String phone) {
        Contact c = new Contact(first, last, email, phone);
        c.setId(id);
        return c;
    }

    @Test
    @DisplayName("create() tidies names, lower-cases the email and formats the phone")
    void createNormalizesInput() {
        when(repository.findByEmailIgnoreCase("mary.jane@example.com")).thenReturn(Optional.empty());
        when(repository.save(any(Contact.class))).thenAnswer(inv -> inv.getArgument(0));

        ContactResponse result = service.create(
                new ContactRequest("  mary   jane ", "watson", "  Mary.Jane@Example.COM ", "(415) 555-0199"));

        ArgumentCaptor<Contact> captor = ArgumentCaptor.forClass(Contact.class);
        verify(repository).save(captor.capture());
        Contact stored = captor.getValue();
        assertThat(stored.getFirstName()).isEqualTo("Mary Jane");
        assertThat(stored.getLastName()).isEqualTo("Watson");
        assertThat(stored.getEmail()).isEqualTo("mary.jane@example.com");
        assertThat(stored.getPhone()).isEqualTo("+14155550199");
        assertThat(result.fullName()).isEqualTo("Mary Jane Watson");
    }

    @Test
    @DisplayName("create() rejects an email that another contact already uses")
    void createRejectsDuplicateEmail() {
        when(repository.findByEmailIgnoreCase("ada.lovelace@example.com"))
                .thenReturn(Optional.of(saved(1, "Ada", "Lovelace", "ada.lovelace@example.com", "+14155550101")));

        assertThatThrownBy(() -> service.create(
                new ContactRequest("Ada", "Byron", "ADA.LOVELACE@example.com", "4155550111")))
                .isInstanceOf(DuplicateEmailException.class)
                .hasMessageContaining("ada.lovelace@example.com");
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("update() lets a contact keep its own email")
    void updateAllowsSameEmailForSameContact() {
        Contact ada = saved(1, "Ada", "Lovelace", "ada@example.com", "+14155550101");
        when(repository.findById(1L)).thenReturn(Optional.of(ada));
        when(repository.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(ada));
        when(repository.saveAndFlush(ada)).thenReturn(ada);

        ContactResponse result = service.update(1L,
                new ContactRequest("Ada", "King", "ada@example.com", "+44 20 7946 0958"));

        assertThat(result.lastName()).isEqualTo("King");
        assertThat(result.phone()).isEqualTo("+442079460958");
    }

    @Test
    @DisplayName("update() refuses to take another contact's email")
    void updateRejectsEmailOwnedBySomeoneElse() {
        Contact ada = saved(1, "Ada", "Lovelace", "ada@example.com", "+14155550101");
        Contact alan = saved(2, "Alan", "Turing", "alan@example.com", "+14155550102");
        when(repository.findById(1L)).thenReturn(Optional.of(ada));
        when(repository.findByEmailIgnoreCase("alan@example.com")).thenReturn(Optional.of(alan));

        assertThatThrownBy(() -> service.update(1L,
                new ContactRequest("Ada", "Lovelace", "alan@example.com", "4155550101")))
                .isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    @DisplayName("get() and delete() report a missing id as ContactNotFoundException")
    void missingContactIsNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99L)).isInstanceOf(ContactNotFoundException.class);
        assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(ContactNotFoundException.class);
    }

    @ParameterizedTest(name = "\"{0}\" is stored as {1}")
    @CsvSource({
            "'(415) 555-0101',    +14155550101",   // 10 digits: North American, +1 added
            "'415.555.0101',      +14155550101",
            "'+44 20 7946 0958',  +442079460958",  // already international
            "'1-415-555-0101',    +14155550101"     // 11 digits: country code typed without +
    })
    @DisplayName("normalizePhone() stores numbers in one E.164 format")
    void phoneNumbersAreNormalized(String input, String expected) {
        assertThat(ContactService.normalizePhone(input)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "\"{0}\" becomes \"{1}\"")
    @CsvSource({
            "'  mary   jane ',  Mary Jane",
            "'johnson-goble',   Johnson-Goble",
            "'o''brien',        O'Brien",
            "'McDonald',        McDonald"   // letters after the first are kept as typed
    })
    @DisplayName("normalizeName() trims spaces and capitalises each part of a name")
    void namesAreTidied(String input, String expected) {
        assertThat(ContactService.normalizeName(input)).isEqualTo(expected);
    }

    @Test
    @DisplayName("normalizePhone() rejects numbers that are too short or too long")
    void phoneWithWrongDigitCountIsRejected() {
        assertThatThrownBy(() -> ContactService.normalizePhone("555-0101"))
                .isInstanceOf(InvalidContactException.class)
                .hasMessageContaining("between 10 and 15 digits");
        assertThatThrownBy(() -> ContactService.normalizePhone("+1234567890123456"))
                .isInstanceOf(InvalidContactException.class);
    }
}
