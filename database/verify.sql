-- =============================================================================
-- verify.sql: check the database directly, without going through the API.
--
-- Every row is one check. "violations" counts rows that break the rule, so a
-- healthy database shows 0 in every row and PASS in the last column.
--
--   ./scripts/verify-db.sh                  (runs this file and a round trip)
--   mysqlsh --sql --uri contacts@127.0.0.1:3307/contactsdb -f database/verify.sql
-- =============================================================================
USE contactsdb;

SELECT check_name, violations, IF(violations = 0, 'PASS', 'FAIL') AS result
FROM (
  -- 1. Schema: Flyway applied both migrations, and both succeeded.
  SELECT '01 Flyway ran V1 and V2 successfully' AS check_name,
         2 - (SELECT COUNT(*) FROM flyway_schema_history
               WHERE version IN ('1', '2') AND success = 1) AS violations
  UNION ALL
  -- 2. Schema: the contact table has exactly the 7 columns V1 created.
  SELECT '02 contact table has its 7 columns',
         ABS(7 - (SELECT COUNT(*) FROM information_schema.columns
                   WHERE table_schema = 'contactsdb' AND table_name = 'contact'
                     AND column_name IN ('id','first_name','last_name','email','phone','created_at','updated_at')))
  UNION ALL
  -- 3. Schema: the unique constraint on email exists (the last line of defence).
  SELECT '03 unique constraint uk_contact_email exists',
         1 - (SELECT COUNT(*) FROM information_schema.table_constraints
               WHERE table_schema = 'contactsdb' AND table_name = 'contact'
                 AND constraint_name = 'uk_contact_email' AND constraint_type = 'UNIQUE')
  UNION ALL
  -- 4. Rule: no two contacts share an email, even in different case.
  SELECT '04 no duplicate emails (any case)',
         (SELECT COUNT(*) FROM (SELECT LOWER(email) FROM contact
                                GROUP BY LOWER(email) HAVING COUNT(*) > 1) d)
  UNION ALL
  -- 5. Rule: emails are stored trimmed and lower-case. BINARY makes the
  --    comparison case-sensitive (the table's collation ignores case).
  SELECT '05 emails are trimmed and lower-case',
         (SELECT COUNT(*) FROM contact
           WHERE BINARY email <> BINARY LOWER(TRIM(email)))
  UNION ALL
  -- 6. Rule: phones are stored as + and 10 to 15 digits (E.164 style).
  SELECT '06 phones look like +<10-15 digits>',
         (SELECT COUNT(*) FROM contact WHERE phone NOT REGEXP '^[+][0-9]{10,15}$')
  UNION ALL
  -- 7. Rule: names are trimmed and have no double spaces.
  SELECT '07 names are trimmed, single-spaced',
         (SELECT COUNT(*) FROM contact
           WHERE first_name <> TRIM(first_name) OR last_name <> TRIM(last_name)
              OR first_name LIKE '%  %' OR last_name LIKE '%  %')
  UNION ALL
  -- 8. Rule: names start with a capital letter.
  SELECT '08 names start with a capital letter',
         (SELECT COUNT(*) FROM contact
           WHERE BINARY LEFT(first_name, 1) <> BINARY UPPER(LEFT(first_name, 1))
              OR BINARY LEFT(last_name, 1)  <> BINARY UPPER(LEFT(last_name, 1)))
  UNION ALL
  -- 9. Required fields: nothing blank slipped past validation.
  SELECT '09 no blank required fields',
         (SELECT COUNT(*) FROM contact
           WHERE TRIM(first_name) = '' OR TRIM(last_name) = ''
              OR TRIM(email) = '' OR TRIM(phone) = '')
  UNION ALL
  -- 10. Audit columns: a row is never updated before it was created.
  SELECT '10 updated_at is never before created_at',
         (SELECT COUNT(*) FROM contact WHERE updated_at < created_at)
) checks;
