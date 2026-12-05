-- =============================================================================
-- queries.sql: handy queries for looking around the contacts database.
-- Run them one at a time in MySQL Shell, MySQL Workbench or any SQL client:
--
--   host 127.0.0.1   port 3307   database contactsdb
--   user contacts    password contacts   (the defaults in docker-compose.yml)
-- =============================================================================
USE contactsdb;

-- Which tables exist? (contact, plus Flyway's own history table)
SHOW TABLES;

-- The table's columns, types and keys, exactly as V1 created them.
DESCRIBE contact;

-- Every index, including the PRIMARY key and the unique email index.
SHOW INDEX FROM contact;

-- Flyway's record of every migration it has run.
SELECT installed_rank, version, description, script, installed_on, success
FROM flyway_schema_history ORDER BY installed_rank;

-- All contacts, in the same order the API returns them.
SELECT id, first_name, last_name, email, phone, created_at, updated_at
FROM contact ORDER BY last_name, first_name;

-- How many contacts there are.
SELECT COUNT(*) AS contacts FROM contact;

-- What the search box does: first name, last name or email contains the text.
SET @q = 'love';
SELECT id, first_name, last_name, email FROM contact
WHERE first_name LIKE CONCAT('%', @q, '%')
   OR last_name  LIKE CONCAT('%', @q, '%')
   OR email      LIKE CONCAT('%', @q, '%')
ORDER BY last_name, first_name;

-- Contacts per country code: +1 is the North American default.
SELECT CASE WHEN phone LIKE '+1%' AND LENGTH(phone) = 12 THEN '+1'
            ELSE LEFT(phone, 3) END AS country_code,
       COUNT(*) AS contacts
FROM contact GROUP BY country_code ORDER BY contacts DESC;

-- Contacts changed after they were created (edited at least once).
SELECT id, first_name, last_name, created_at, updated_at
FROM contact WHERE updated_at > created_at ORDER BY updated_at DESC;

-- Prove the database itself blocks a duplicate email. This INSERT must fail
-- with "Duplicate entry ... for key 'contact.uk_contact_email'".
-- INSERT INTO contact (first_name, last_name, email, phone, created_at, updated_at)
-- SELECT 'Copy', 'Cat', email, '+15125550100', NOW(6), NOW(6) FROM contact LIMIT 1;
