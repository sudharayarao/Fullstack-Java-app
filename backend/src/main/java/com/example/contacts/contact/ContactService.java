package com.example.contacts.contact;

import com.example.contacts.error.ContactNotFoundException;
import com.example.contacts.error.DuplicateEmailException;
import com.example.contacts.error.InvalidContactException;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The business layer. Controllers stay thin; every rule about what a valid
 * contact is lives here, where it is easy to unit test.
 *
 * <h2>Business rules</h2>
 * <ol>
 *   <li><b>Tidy names</b>: trim, collapse inner spaces, capitalise each part
 *       ({@code "  mary   jane "} becomes {@code "Mary Jane"},
 *       {@code "o'brien-smith"} becomes {@code "O'Brien-Smith"}).</li>
 *   <li><b>One contact per email</b>: emails are stored in lower case and must
 *       be unique; a clash is reported as HTTP 409 Conflict.</li>
 *   <li><b>Phone numbers in one format</b>: formatting characters are removed
 *       and the number is stored in E.164 style ({@code +14155550101}). A bare
 *       10-digit number is treated as North American and gets {@code +1}.
 *       Anything with fewer than 10 or more than 15 digits is rejected.</li>
 * </ol>
 */
@Service
@Transactional(readOnly = true)
public class ContactService {

    static final int MIN_PHONE_DIGITS = 10;
    static final int MAX_PHONE_DIGITS = 15; // the E.164 maximum

    private final ContactRepository repository;

    public ContactService(ContactRepository repository) { // constructor injection
        this.repository = repository;
    }

    public List<ContactResponse> list(String searchTerm) {
        List<Contact> contacts = (searchTerm == null || searchTerm.isBlank())
                ? repository.findAllByOrderByLastNameAscFirstNameAsc()
                : repository.search(searchTerm.trim());
        return contacts.stream().map(ContactResponse::from).toList();
    }

    public ContactResponse get(long id) {
        return ContactResponse.from(find(id));
    }

    @Transactional
    public ContactResponse create(ContactRequest request) {
        String email = normalizeEmail(request.email());
        repository.findByEmailIgnoreCase(email).ifPresent(existing -> {
            throw new DuplicateEmailException(email);
        });
        Contact contact = new Contact(
                normalizeName(request.firstName()),
                normalizeName(request.lastName()),
                email,
                normalizePhone(request.phone()));
        return ContactResponse.from(repository.save(contact));
    }

    @Transactional
    public ContactResponse update(long id, ContactRequest request) {
        Contact contact = find(id);
        String email = normalizeEmail(request.email());
        // Keeping your own email is fine; taking someone else's is not.
        repository.findByEmailIgnoreCase(email)
                .filter(other -> !other.getId().equals(contact.getId()))
                .ifPresent(other -> {
                    throw new DuplicateEmailException(email);
                });
        contact.setFirstName(normalizeName(request.firstName()));
        contact.setLastName(normalizeName(request.lastName()));
        contact.setEmail(email);
        contact.setPhone(normalizePhone(request.phone()));
        // No save() call needed: the entity is "managed", so JPA writes the
        // changes when the transaction commits. saveAndFlush makes the
        // UPDATE (and the updated_at timestamp) happen right now.
        return ContactResponse.from(repository.saveAndFlush(contact));
    }

    @Transactional
    public void delete(long id) {
        repository.delete(find(id));
    }

    private Contact find(long id) {
        return repository.findById(id).orElseThrow(() -> new ContactNotFoundException(id));
    }

    // ---- Business rule helpers (package-private so tests can call them) ----

    static String normalizeName(String raw) {
        String collapsed = raw.trim().replaceAll("\\s+", " ");
        StringBuilder out = new StringBuilder(collapsed.length());
        boolean startOfWord = true;
        for (char ch : collapsed.toCharArray()) {
            // Upper-case the first letter of every part: "jean-luc o'brien" -> "Jean-Luc O'Brien".
            out.append(startOfWord ? Character.toUpperCase(ch) : ch);
            startOfWord = ch == ' ' || ch == '-' || ch == '\'';
        }
        return out.toString();
    }

    static String normalizeEmail(String raw) {
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    static String normalizePhone(String raw) {
        String trimmed = raw.trim();
        boolean international = trimmed.startsWith("+");
        String digits = trimmed.replaceAll("[^0-9]", "");
        if (digits.length() < MIN_PHONE_DIGITS || digits.length() > MAX_PHONE_DIGITS) {
            throw new InvalidContactException("phone",
                    "Phone must have between " + MIN_PHONE_DIGITS + " and " + MAX_PHONE_DIGITS + " digits");
        }
        if (!international && digits.length() == 10) {
            return "+1" + digits; // North American number without a country code
        }
        return "+" + digits;
    }
}
