# 5. Testing with JUnit 5

Tests prove the rules from Chapter 4 hold, and keep holding after every change. We write
three kinds, from fastest and narrowest to slowest and widest. This is the classic
**test pyramid**:

```
            ▲ fewer, slower, more realistic
           ╱ ╲      ContactsApiApplicationTests  @SpringBootTest   whole app starts      (1)
          ╱   ╲     ContactRepositoryTest        @DataJpaTest      JPA + Flyway + H2     (3)
         ╱     ╲    ContactControllerTest        @WebMvcTest       HTTP layer only       (6)
        ╱_______╲   ContactServiceTest           plain JUnit+Mockito, no Spring at all  (14)
            ▼ more, faster, more focused
```

The test libraries came with the `*-test` starters in Chapter 3: **JUnit 5** (runs tests),
**AssertJ** (`assertThat(...)`), **Mockito** (fake objects), **MockMvc** (fake HTTP calls).

## Test configuration: H2 instead of MySQL

Tests should run anywhere, without Docker. So tests use **H2**, an in-memory database, in
MySQL compatibility mode. Spring Boot loads `src/test/resources/application.properties`
instead of the main one during tests:

### `backend/src/test/resources/application.properties`

```properties
spring.datasource.url=jdbc:h2:mem:contacts;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1
spring.datasource.username=sa
spring.datasource.password=
# Use the datasource above in @DataJpaTest instead of replacing it.
spring.test.database.replace=none
```

Flyway runs the **same** V1 and V2 scripts against H2, so the tests also prove the
migrations are valid.

## 1. Unit tests: the business rules (`ContactServiceTest`)

No Spring, no database. The repository is a Mockito **mock**: a fake whose answers we script.

```java
@ExtendWith(MockitoExtension.class)
class ContactServiceTest {

    @Mock ContactRepository repository;    // fake
    @InjectMocks ContactService service;    // real service, given the fake

    @Test
    @DisplayName("create() tidies names, lower-cases the email and formats the phone")
    void createNormalizesInput() {
        // Arrange: no existing contact with that email; save() returns what it gets
        when(repository.findByEmailIgnoreCase("mary.jane@example.com")).thenReturn(Optional.empty());
        when(repository.save(any(Contact.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        ContactResponse result = service.create(
                new ContactRequest("  mary   jane ", "watson", "  Mary.Jane@Example.COM ", "(415) 555-0199"));

        // Assert: capture what the service tried to save
        ArgumentCaptor<Contact> captor = ArgumentCaptor.forClass(Contact.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getFirstName()).isEqualTo("Mary Jane");
        assertThat(captor.getValue().getEmail()).isEqualTo("mary.jane@example.com");
        assertThat(captor.getValue().getPhone()).isEqualTo("+14155550199");
        assertThat(result.fullName()).isEqualTo("Mary Jane Watson");
    }

    @Test
    void createRejectsDuplicateEmail() {
        when(repository.findByEmailIgnoreCase("ada.lovelace@example.com"))
                .thenReturn(Optional.of(saved(1, "Ada", "Lovelace", "ada.lovelace@example.com", "+14155550101")));

        assertThatThrownBy(() -> service.create(
                new ContactRequest("Ada", "Byron", "ADA.LOVELACE@example.com", "4155550111")))
                .isInstanceOf(DuplicateEmailException.class);
        verify(repository, never()).save(any());      // nothing was written
    }

    @ParameterizedTest(name = "\"{0}\" is stored as {1}")
    @CsvSource({
            "'(415) 555-0101',    +14155550101",
            "'415.555.0101',      +14155550101",
            "'+44 20 7946 0958',  +442079460958",
            "'1-415-555-0101',    +14155550101"
    })
    void phoneNumbersAreNormalized(String input, String expected) {
        assertThat(ContactService.normalizePhone(input)).isEqualTo(expected);
    }
}
```

Every test follows **Arrange, Act, Assert**. `@ParameterizedTest` runs one test method once
per CSV row: four phone formats, one method. The full class also covers: keeping your own
email on update, taking someone else's email, unknown ids, name tidying and wrong digit counts.

## 2. Web slice tests: the HTTP contract (`ContactControllerTest`)

`@WebMvcTest` starts **only** the web layer: controller, JSON conversion, validation and the
exception handler. The service is replaced by a mock with `@MockitoBean`. `MockMvc` sends fake
HTTP requests, with no real server or port.

```java
@WebMvcTest(ContactController.class)
class ContactControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean ContactService service;

    @Test
    void createValidatesInput() throws Exception {
        mvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"","lastName":"Lovelace",
                                 "email":"not-an-email","phone":"call me"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstName").value("First name is required"))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.phone").exists());
        verifyNoInteractions(service);   // bad input never reached the business layer
    }

    @Test
    void duplicateEmailIs409() throws Exception {
        when(service.create(any())).thenThrow(new DuplicateEmailException("ada@example.com"));
        mvc.perform(post("/api/contacts").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Ada","lastName":"Lovelace",
                                 "email":"ada@example.com","phone":"415-555-0101"}"""))
                .andExpect(status().isConflict());
    }
}
```

`jsonPath("$.errors.firstName")` reads a value out of the JSON response, like a path in a
folder tree. The full class also checks 201 + `Location`, 404s, and that spaces around an
email are trimmed rather than rejected.

## 3. Persistence slice tests: the real SQL (`ContactRepositoryTest`)

`@DataJpaTest` starts JPA, Flyway and the H2 database, nothing else. Each test runs in a
transaction that is **rolled back** afterwards, so tests cannot affect each other.

```java
@DataJpaTest
class ContactRepositoryTest {

    @Autowired ContactRepository repository;

    @Test
    void seedDataIsSortedLikeAPhoneBook() {
        List<String> lastNames = repository.findAllByOrderByLastNameAscFirstNameAsc()
                .stream().map(Contact::getLastName).toList();
        assertThat(lastNames).containsExactly("Hopper", "Lovelace", "Turing");
    }

    @Test
    void searchIsCaseInsensitive() {
        assertThat(repository.search("GRACE")).extracting(Contact::getLastName).containsExactly("Hopper");
        assertThat(repository.search("example.com")).hasSize(3);
    }

    @Test
    void saveAndUniqueEmail() {
        repository.saveAndFlush(new Contact("Katherine", "Johnson", "katherine@example.com", "+17575550100"));
        assertThatThrownBy(() -> repository.saveAndFlush(
                new Contact("Kate", "J", "katherine@example.com", "+17575550101")))
                .isInstanceOf(DataIntegrityViolationException.class);   // the UNIQUE index works
    }
}
```

## 4. The smoke test of the whole context

`ContactsApiApplicationTests` (generated by start.spring.io) has one empty test annotated
`@SpringBootTest`. It passes only if the **entire** application can start: every bean wired,
Flyway applied, Hibernate's `validate` happy with the entity. Small, but it catches a lot.

## Run them

```bash
cd backend
./mvnw test
```

```
Tests run: 14, Failures: 0, Errors: 0 -- in ContactServiceTest
Tests run: 6,  Failures: 0, Errors: 0 -- in ContactControllerTest
Tests run: 3,  Failures: 0, Errors: 0 -- in ContactRepositoryTest
Tests run: 1,  Failures: 0, Errors: 0 -- in ContactsApiApplicationTests
Tests run: 24, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

**Try breaking it:** in `normalizePhone`, change `"+1" + digits` to `"+" + digits`. Run the
tests: three fail and tell you exactly which input produced which wrong output. Undo the change.

Next: [6. The Angular UI](06-angular-ui.md)
