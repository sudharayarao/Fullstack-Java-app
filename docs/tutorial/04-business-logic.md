# 4. Business rules and error handling

A real app is more than CRUD plumbing: it has **rules** about what valid data is. Where do
they belong?

| Layer | Should it hold business rules? |
|---|---|
| Angular UI | only for instant feedback; anyone can bypass the browser with `curl` |
| Controller | no; it only translates HTTP |
| **Service** | **yes**: one place, easy to unit test, used by every caller |
| Database | as a last safety net (UNIQUE, NOT NULL) |

## The rules

| # | Rule | Example |
|---|---|---|
| 1 | Tidy names: trim, collapse spaces, capitalise each part | `"  mary   jane "` → `Mary Jane`, `o'brien-smith` → `O'Brien-Smith` |
| 2 | One contact per email: store lower case, reject duplicates with **409 Conflict** | `Ada@Example.COM` = `ada@example.com` |
| 3 | One phone format (E.164): keep digits, add `+1` to bare 10-digit numbers | `(415) 555-0101` → `+14155550101` |
| 4 | A phone has 10 to 15 digits, otherwise **400 Bad Request** | `555-0101` is rejected |

## Step 1: exceptions that say what went wrong

Create package `com.example.contacts.error` with three small classes:

```java
/** Mapped to HTTP 404. */
public class ContactNotFoundException extends RuntimeException {
    public ContactNotFoundException(long id) { super("Contact " + id + " was not found"); }
}

/** Mapped to HTTP 409. */
public class DuplicateEmailException extends RuntimeException {
    public DuplicateEmailException(String email) {
        super("A contact with email " + email + " already exists");
    }
}

/** A business rule failed for one field. Mapped to HTTP 400. */
public class InvalidContactException extends RuntimeException {
    private final String field;
    public InvalidContactException(String field, String message) { super(message); this.field = field; }
    public String getField() { return field; }
}
```

The service throws them; it does not know or care about HTTP status codes.

## Step 2: the rules in the service

Replace the first version of `ContactService` with the final one. The important parts:

```java
@Transactional
public ContactResponse create(ContactRequest request) {
    String email = normalizeEmail(request.email());
    repository.findByEmailIgnoreCase(email).ifPresent(existing -> {
        throw new DuplicateEmailException(email);                     // rule 2
    });
    Contact contact = new Contact(
            normalizeName(request.firstName()),                       // rule 1
            normalizeName(request.lastName()),
            email,
            normalizePhone(request.phone()));                         // rules 3 and 4
    return ContactResponse.from(repository.save(contact));
}

@Transactional
public ContactResponse update(long id, ContactRequest request) {
    Contact contact = find(id);
    String email = normalizeEmail(request.email());
    // Keeping your own email is fine; taking someone else's is not.
    repository.findByEmailIgnoreCase(email)
            .filter(other -> !other.getId().equals(contact.getId()))
            .ifPresent(other -> { throw new DuplicateEmailException(email); });
    contact.setFirstName(normalizeName(request.firstName()));
    contact.setLastName(normalizeName(request.lastName()));
    contact.setEmail(email);
    contact.setPhone(normalizePhone(request.phone()));
    return ContactResponse.from(repository.saveAndFlush(contact));
}

private Contact find(long id) {
    return repository.findById(id).orElseThrow(() -> new ContactNotFoundException(id));
}
```

Note the **update** subtlety: when you edit Ada and keep her email, `findByEmailIgnoreCase`
finds *Ada herself*. That is not a duplicate, so we filter out the contact being edited.

The rule helpers are small, pure functions: input in, output out, no database. That makes
them trivial to test.

```java
static String normalizeName(String raw) {
    String collapsed = raw.trim().replaceAll("\\s+", " ");
    StringBuilder out = new StringBuilder(collapsed.length());
    boolean startOfWord = true;
    for (char ch : collapsed.toCharArray()) {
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
    if (digits.length() < 10 || digits.length() > 15) {
        throw new InvalidContactException("phone", "Phone must have between 10 and 15 digits");
    }
    if (!international && digits.length() == 10) {
        return "+1" + digits;            // North American number without a country code
    }
    return "+" + digits;
}
```

> Why `Locale.ROOT`? `toLowerCase()` uses the computer's language. On a Turkish system
> `"I".toLowerCase()` is a dotless `ı`, which would break email matching. `Locale.ROOT` gives
> the same result everywhere.

## Step 3: one error format for the whole API

Without help, Spring returns a different JSON shape for each kind of failure. A
`@RestControllerAdvice` catches exceptions from **all** controllers and turns them into one
standard shape, [RFC 9457 Problem Details](https://www.rfc-editor.org/rfc/rfc9457)
(`ProblemDetail` in Spring):

### `error/GlobalExceptionHandler.java`

```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)       // @Valid failed
    ProblemDetail onValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(fe -> errors.putIfAbsent(fe.getField(), fe.getDefaultMessage()));
        return problem(HttpStatus.BAD_REQUEST, "Validation failed",
                "One or more fields are invalid", errors);
    }

    @ExceptionHandler(InvalidContactException.class)
    ProblemDetail onInvalid(InvalidContactException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Validation failed", ex.getMessage(),
                Map.of(ex.getField(), ex.getMessage()));
    }

    @ExceptionHandler(ContactNotFoundException.class)
    ProblemDetail onNotFound(ContactNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Contact not found", ex.getMessage(), null);
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ProblemDetail onDuplicate(DuplicateEmailException ex) {
        return problem(HttpStatus.CONFLICT, "Duplicate email", ex.getMessage(),
                Map.of("email", ex.getMessage()));
    }

    /** Safety net: two requests raced past the service check and hit the UNIQUE index. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail onConstraint(DataIntegrityViolationException ex) {
        return problem(HttpStatus.CONFLICT, "Duplicate email",
                "A contact with this email already exists",
                Map.of("email", "A contact with this email already exists"));
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail,
                                         Map<String, String> errors) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        if (errors != null) pd.setProperty("errors", errors);
        return pd;
    }
}
```

The `errors` map is keyed by **field name**. In Chapter 6 the Angular form reads it and shows
each message under the matching input box.

## Step 4: see the rules work

Restart the API (`Ctrl+C`, then `./mvnw spring-boot:run`). Because the old Katherine row from
Chapter 3 is still there, start with a clean database: `docker compose down -v`, then
`docker compose up -d db`.

```bash
API=http://localhost:8080/api/contacts
JSON='Content-Type: application/json'

# messy input is cleaned up
curl -X POST $API -H "$JSON" -d '{"firstName":"  katherine ","lastName":"johnson","email":" Katherine@NASA.gov ","phone":"(757) 555-0100"}'
# → "fullName":"Katherine Johnson","email":"katherine@nasa.gov","phone":"+17575550100"

# same email, different case → 409
curl -X POST $API -H "$JSON" -d '{"firstName":"K","lastName":"J","email":"KATHERINE@nasa.gov","phone":"7575550101"}'

# too few digits → 400
curl -X POST $API -H "$JSON" -d '{"firstName":"A","lastName":"B","email":"a@b.com","phone":"555-0101"}'

# unknown id → 404
curl -i $API/999
```

Next: [5. Testing with JUnit 5](05-testing.md)
