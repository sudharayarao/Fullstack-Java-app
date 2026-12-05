package com.example.contacts.contact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Persistence slice test: starts JPA + Flyway against an in-memory H2
 * database in MySQL mode (see src/test/resources/application.properties).
 * The real migration scripts run, so this also proves V1 and V2 are valid.
 * Each test runs in a transaction that is rolled back afterwards.
 */
@DataJpaTest
class ContactRepositoryTest {

    @Autowired
    ContactRepository repository;

    @Test
    @DisplayName("Flyway seed data is loaded and sorted by last name")
    void seedDataIsSortedLikeAPhoneBook() {
        List<String> lastNames = repository.findAllByOrderByLastNameAscFirstNameAsc()
                .stream().map(Contact::getLastName).toList();

        assertThat(lastNames).containsExactly("Hopper", "Lovelace", "Turing");
    }

    @Test
    @DisplayName("search() matches first name, last name or email, ignoring case")
    void searchIsCaseInsensitive() {
        assertThat(repository.search("GRACE")).extracting(Contact::getLastName).containsExactly("Hopper");
        assertThat(repository.search("turing@")).extracting(Contact::getFirstName).containsExactly("Alan");
        assertThat(repository.search("example.com")).hasSize(3);
    }

    @Test
    @DisplayName("save() fills id and audit timestamps; the UNIQUE email index blocks duplicates")
    void saveAndUniqueEmail() {
        Contact saved = repository.saveAndFlush(
                new Contact("Katherine", "Johnson", "katherine@example.com", "+17575550100"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(repository.findByEmailIgnoreCase("KATHERINE@example.com")).isPresent();

        assertThatThrownBy(() -> repository.saveAndFlush(
                new Contact("Kate", "J", "katherine@example.com", "+17575550101")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
