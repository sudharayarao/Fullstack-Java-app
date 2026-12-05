-- V1: the one and only table of the app.
-- Flyway runs every V<n>__*.sql file once, in order, and records it in
-- the flyway_schema_history table, so the schema is versioned like code.
CREATE TABLE contact (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    first_name  VARCHAR(50)  NOT NULL,
    last_name   VARCHAR(50)  NOT NULL,
    email       VARCHAR(120) NOT NULL,
    phone       VARCHAR(16)  NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    CONSTRAINT pk_contact PRIMARY KEY (id),
    -- Business rule enforced twice: in ContactService (friendly 409 error)
    -- and here (the database is the last line of defence).
    CONSTRAINT uk_contact_email UNIQUE (email)
);
