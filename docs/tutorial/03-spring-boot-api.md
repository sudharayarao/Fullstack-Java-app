# 3. The REST API with Spring Boot

The middle tier is a Spring Boot application. It is organised in layers, and each class has
exactly one job:

```
HTTP request
   │
   ▼
ContactController   "which URL and verb?"      → turns HTTP into method calls
   │
   ▼
ContactService      "is this allowed?"         → business rules (Chapter 4)
   │
   ▼
ContactRepository   "how do I store it?"       → SQL, written for us by Spring Data JPA
   │
   ▼
MySQL
```

Data also comes in three shapes, so the outside world never sees the database layout:

| Shape | Class | Used for |
|---|---|---|
| request | `ContactRequest` (record) | the JSON the client sends |
| entity | `Contact` (JPA `@Entity`) | one row of the `contact` table |
| response | `ContactResponse` (record) | the JSON we send back |

## Step 1: generate the project

[start.spring.io](https://start.spring.io) builds an empty, correctly configured project. Use the
website (Maven, Java 17, group `com.example`, artifact `contacts-api`, package
`com.example.contacts`) with the dependencies **Spring Web, Spring Data JPA, Validation, MySQL
Driver, Flyway Migration, H2 Database, Spring Boot Actuator**, or run:

```bash
curl https://start.spring.io/starter.zip \
  -d type=maven-project -d language=java -d javaVersion=17 \
  -d groupId=com.example -d artifactId=contacts-api -d name=contacts-api \
  -d packageName=com.example.contacts \
  -d dependencies=web,data-jpa,validation,mysql,flyway,h2,actuator \
  -o backend.zip
mkdir backend && cd backend && unzip ../backend.zip && rm ../backend.zip
```

Two small edits to `pom.xml`:

1. Remove the `spring-boot-h2console` dependency (we do not need the H2 web console).
2. Change H2's `<scope>runtime</scope>` to `<scope>test</scope>`: H2 is an in-memory database
   we use **only in tests** (Chapter 5). The real app always uses MySQL.

What the starters give you:

| Dependency | Gives you |
|---|---|
| `spring-boot-starter-webmvc` | an embedded Tomcat web server, `@RestController`, JSON (Jackson) |
| `spring-boot-starter-data-jpa` | Hibernate + Spring Data repositories |
| `spring-boot-starter-validation` | `@NotBlank`, `@Email`, `@Size`, ... |
| `spring-boot-starter-flyway` + `flyway-mysql` | runs `db/migration/*.sql` at start-up |
| `mysql-connector-j` | the JDBC driver that talks to MySQL |
| `spring-boot-starter-actuator` | `/actuator/health`, used by Docker in Chapter 8 |
| `*-test` starters | JUnit 5, AssertJ, Mockito, MockMvc (Chapter 5) |

> This repo uses Spring Boot **4.2.0**. If start.spring.io offers a newer version, that is fine;
> the code here works the same.

## Step 2: configuration

### `backend/src/main/resources/application.properties`

```properties
spring.application.name=contacts-api
server.port=${PORT:8080}

# Database: environment variable, or the default after the colon
spring.datasource.url=${DB_URL:jdbc:mysql://localhost:3307/contactsdb}
spring.datasource.username=${DB_USERNAME:contacts}
spring.datasource.password=${DB_PASSWORD:contacts}

# Flyway owns the schema. Hibernate only checks that entities match the tables.
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.open-in-view=false

# GET /actuator/health
management.endpoints.web.exposure.include=health,info
management.endpoint.health.probes.enabled=true
```

`${DB_URL:...}` is the key idea: **the same jar** runs on your laptop (defaults point at
`localhost:3307`) and in Docker (Chapter 8 sets `DB_URL=jdbc:mysql://db:3306/contactsdb`).

`ddl-auto=validate` means Hibernate never changes tables; if the entity and the table disagree,
the app refuses to start, which catches mistakes early.

## Step 3: the schema (Flyway migrations)

### `backend/src/main/resources/db/migration/V1__create_contact_table.sql`

```sql
CREATE TABLE contact (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    first_name  VARCHAR(50)  NOT NULL,
    last_name   VARCHAR(50)  NOT NULL,
    email       VARCHAR(120) NOT NULL,
    phone       VARCHAR(16)  NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    CONSTRAINT pk_contact PRIMARY KEY (id),
    CONSTRAINT uk_contact_email UNIQUE (email)
);
```

### `backend/src/main/resources/db/migration/V2__seed_sample_contacts.sql`

```sql
INSERT INTO contact (first_name, last_name, email, phone, created_at, updated_at) VALUES
    ('Ada',   'Lovelace', 'ada.lovelace@example.com', '+14155550101', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Alan',  'Turing',   'alan.turing@example.com',  '+14155550102', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Grace', 'Hopper',   'grace.hopper@example.com', '+14155550103', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
```

The file name format matters: `V<number>__<description>.sql`, with **two** underscores.

## Step 4: the entity

### `backend/src/main/java/com/example/contacts/contact/Contact.java`

```java
@Entity
@Table(name = "contact")
public class Contact {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) // MySQL AUTO_INCREMENT
    private Long id;

    @Column(name = "first_name", nullable = false, length = 50)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 50)
    private String lastName;

    @Column(nullable = false, length = 120, unique = true)
    private String email;

    @Column(nullable = false, length = 16)
    private String phone;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Contact() { }                       // JPA needs a no-argument constructor

    public Contact(String firstName, String lastName, String email, String phone) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.phone = phone;
    }

    @PrePersist                                    // just before INSERT
    void onCreate() { createdAt = Instant.now(); updatedAt = createdAt; }

    @PreUpdate                                     // just before UPDATE
    void onUpdate() { updatedAt = Instant.now(); }

    // getters and setters for every field (see the file in the repo)
}
```

JPA maps the class to the table, each field to a column. `@PrePersist`/`@PreUpdate` are
*lifecycle callbacks*: the timestamps fill themselves in, so no other code can forget them.

## Step 5: the repository

### `backend/src/main/java/com/example/contacts/contact/ContactRepository.java`

```java
public interface ContactRepository extends JpaRepository<Contact, Long> {

    Optional<Contact> findByEmailIgnoreCase(String email);

    List<Contact> findAllByOrderByLastNameAscFirstNameAsc();

    @Query("""
            SELECT c FROM Contact c
            WHERE LOWER(c.firstName) LIKE LOWER(CONCAT('%', :term, '%'))
               OR LOWER(c.lastName)  LIKE LOWER(CONCAT('%', :term, '%'))
               OR LOWER(c.email)     LIKE LOWER(CONCAT('%', :term, '%'))
            ORDER BY c.lastName, c.firstName
            """)
    List<Contact> search(@Param("term") String term);
}
```

It is an **interface with no implementation**. At start-up Spring Data generates the class:

- `JpaRepository` already gives `save`, `findById`, `findAll`, `delete`, `count`, ...
- `findByEmailIgnoreCase` is a **derived query**: Spring reads the method name and writes
  `WHERE LOWER(email) = LOWER(?)`.
- `search` uses an explicit **JPQL** query (it names the Java class `Contact` and its fields,
  not the table), because the derived name would be unreadably long.

## Step 6: request and response records

### `ContactRequest.java` (same package)

```java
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

    public ContactRequest {               // compact constructor: runs before validation
        firstName = trim(firstName);
        lastName = trim(lastName);
        email = trim(email);
        phone = trim(phone);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
```

A Java `record` is an immutable data class: fields, constructor, getters (`firstName()`),
`equals`/`hashCode` are generated. The annotations are **Bean Validation** rules, checked
automatically when the controller marks the parameter `@Valid`.

### `ContactResponse.java`

```java
public record ContactResponse(Long id, String firstName, String lastName, String fullName,
                              String email, String phone, Instant createdAt, Instant updatedAt) {

    static ContactResponse from(Contact c) {
        return new ContactResponse(c.getId(), c.getFirstName(), c.getLastName(),
                c.getFirstName() + " " + c.getLastName(),
                c.getEmail(), c.getPhone(), c.getCreatedAt(), c.getUpdatedAt());
    }
}
```

`fullName` does not exist in the table: the response shape is free to differ from the entity.

## Step 7: a first, simple service

Chapter 4 adds the business rules. For now the service just passes data through:

### `ContactService.java` (first version)

```java
@Service
@Transactional(readOnly = true)
public class ContactService {

    private final ContactRepository repository;

    public ContactService(ContactRepository repository) {   // constructor injection
        this.repository = repository;
    }

    public List<ContactResponse> list(String searchTerm) {
        List<Contact> contacts = (searchTerm == null || searchTerm.isBlank())
                ? repository.findAllByOrderByLastNameAscFirstNameAsc()
                : repository.search(searchTerm.trim());
        return contacts.stream().map(ContactResponse::from).toList();
    }

    public ContactResponse get(long id) { return ContactResponse.from(find(id)); }

    @Transactional
    public ContactResponse create(ContactRequest r) {
        return ContactResponse.from(repository.save(
                new Contact(r.firstName(), r.lastName(), r.email(), r.phone())));
    }

    @Transactional
    public ContactResponse update(long id, ContactRequest r) {
        Contact c = find(id);
        c.setFirstName(r.firstName());
        c.setLastName(r.lastName());
        c.setEmail(r.email());
        c.setPhone(r.phone());
        return ContactResponse.from(repository.saveAndFlush(c));
    }

    @Transactional
    public void delete(long id) { repository.delete(find(id)); }

    private Contact find(long id) {
        return repository.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Contact " + id + " was not found"));
    }
}
```

- `@Service` registers the class as a Spring **bean**; Spring creates one instance and
  passes ("injects") the repository into its constructor.
- `@Transactional` wraps each method in a database transaction: all of it is saved, or none.
  `readOnly = true` on the class is the default for reads; writing methods override it.

## Step 8: the controller

### `ContactController.java`

```java
@RestController
@RequestMapping("/api/contacts")
public class ContactController {

    private final ContactService service;

    public ContactController(ContactService service) { this.service = service; }

    @GetMapping
    public List<ContactResponse> list(@RequestParam(name = "q", required = false) String q) {
        return service.list(q);
    }

    @GetMapping("/{id}")
    public ContactResponse get(@PathVariable long id) { return service.get(id); }

    @PostMapping
    public ResponseEntity<ContactResponse> create(@Valid @RequestBody ContactRequest request) {
        ContactResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/contacts/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public ContactResponse update(@PathVariable long id, @Valid @RequestBody ContactRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
```

| Annotation | Meaning |
|---|---|
| `@RestController` | every method's return value is written as JSON |
| `@RequestMapping("/api/contacts")` | common URL prefix |
| `@GetMapping`, `@PostMapping`, ... | HTTP verb + optional sub-path |
| `@PathVariable` | `{id}` in the URL |
| `@RequestParam` | `?q=...` in the URL |
| `@RequestBody` | JSON body → `ContactRequest` |
| `@Valid` | run the Bean Validation rules first; if they fail, return 400 |

REST conventions used: **201 Created** with a `Location` header for POST, **204 No Content**
for DELETE.

## Step 9: run it

With MySQL from Chapter 2 still running:

```bash
cd backend
./mvnw spring-boot:run          # Windows PowerShell: .\mvnw spring-boot:run
```

Watch the log: Flyway reports `Successfully applied 2 migrations`, then Tomcat starts on 8080.
In another terminal:

```bash
curl http://localhost:8080/api/contacts
curl -i -X POST http://localhost:8080/api/contacts -H "Content-Type: application/json" \
     -d '{"firstName":"Katherine","lastName":"Johnson","email":"katherine@nasa.gov","phone":"757-555-0100"}'
curl http://localhost:8080/actuator/health
```

You get the three seed contacts, then `HTTP/1.1 201` with the new contact, then `{"status":"UP"}`.

Now send the same POST again. You get **500 Internal Server Error**: the database's UNIQUE
index blocked the duplicate, but the client gets no useful message. Also `"757-555-0100"` was
stored exactly as typed, so the next person may type `(757) 555 0100` for the same number.
Chapter 4 fixes both.

Next: [4. Business rules and error handling](04-business-logic.md)
