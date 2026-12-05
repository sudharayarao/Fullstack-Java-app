package com.example.contacts.contact;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for contacts.
 *
 * <p>Extending {@link JpaRepository} gives us save, findById, findAll,
 * deleteById and more for free. Spring Data writes the implementation at
 * start-up; we only declare what we need on top.
 */
public interface ContactRepository extends JpaRepository<Contact, Long> {

    /** Derived query: Spring reads the method name and builds the SQL. */
    Optional<Contact> findByEmailIgnoreCase(String email);

    /** Derived query: every contact, sorted like a phone book. */
    List<Contact> findAllByOrderByLastNameAscFirstNameAsc();

    /** Explicit JPQL query for the search box (first name, last name or email). */
    @Query("""
            SELECT c FROM Contact c
            WHERE LOWER(c.firstName) LIKE LOWER(CONCAT('%', :term, '%'))
               OR LOWER(c.lastName)  LIKE LOWER(CONCAT('%', :term, '%'))
               OR LOWER(c.email)     LIKE LOWER(CONCAT('%', :term, '%'))
            ORDER BY c.lastName, c.firstName
            """)
    List<Contact> search(@Param("term") String term);
}
