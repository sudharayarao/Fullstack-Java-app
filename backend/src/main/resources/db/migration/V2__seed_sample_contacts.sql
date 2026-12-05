-- V2: a few sample rows so the UI is not empty on first start.
INSERT INTO contact (first_name, last_name, email, phone, created_at, updated_at) VALUES
    ('Ada',   'Lovelace', 'ada.lovelace@example.com', '+14155550101', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Alan',  'Turing',   'alan.turing@example.com',  '+14155550102', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Grace', 'Hopper',   'grace.hopper@example.com', '+14155550103', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
