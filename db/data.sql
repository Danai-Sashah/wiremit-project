-- data.sql
-- Sample data (fictional people, example.com emails).
-- Dates are relative to NOW() so the queries in queries.sql always return
-- something meaningful, whenever the database is created.
-- Fees follow the rule: 3% of amount, minimum USD 2.00, total = amount + fee.

INSERT INTO customers (id, full_name, email, phone, country, created_at) VALUES
(1, 'Rudo Chikwanha',   'rudo.chikwanha@example.com',   '+263 77 000 0001', 'Zimbabwe',     NOW() - INTERVAL '90 days'),
(2, 'Tendai Mutasa',    'tendai.mutasa@example.com',    '+263 77 000 0002', 'Zimbabwe',     NOW() - INTERVAL '75 days'),
(3, 'Nyasha Sibanda',   'nyasha.sibanda@example.com',   '+27 60 000 0003',  'South Africa', NOW() - INTERVAL '60 days'),
(4, 'Farai Mapfumo',    'farai.mapfumo@example.com',    '+44 7700 000004',  'United Kingdom', NOW() - INTERVAL '5 days');
-- Customer 4 has never sent a transfer (see query c).

INSERT INTO recipients (id, customer_id, full_name, account_number, bank_or_wallet, country, created_at) VALUES
(1, 1, 'Chipo Chikwanha',  '1000000001', 'CBZ Bank',     'Zimbabwe',     NOW() - INTERVAL '89 days'),
(2, 1, 'Tawanda Chikwanha','0770000002', 'EcoCash',      'Zimbabwe',     NOW() - INTERVAL '80 days'),
(3, 2, 'Rutendo Mutasa',   '6300000003', 'FNB',          'South Africa', NOW() - INTERVAL '74 days'),
(4, 3, 'Kuda Sibanda',     '2000000004', 'Capitec Bank', 'South Africa', NOW() - INTERVAL '59 days'),
(5, 4, 'Tatenda Mapfumo',  '0780000005', 'OneMoney',     'Zimbabwe',     NOW() - INTERVAL '4 days');

INSERT INTO transfers (id, customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
-- this month (relative), mixed statuses
(1,  1, 1,  85.50,  2.57,   88.07, 'PAID',      NOW() - INTERVAL '3 hours'),
(2,  1, 2, 120.00,  3.60,  123.60, 'PENDING',   NOW() - INTERVAL '2 hours'),
(3,  1, 1,  47.99,  2.00,   49.99, 'PENDING',   NOW() - INTERVAL '10 minutes'),
(4,  2, 3, 210.75,  6.32,  217.07, 'PAID',      NOW() - INTERVAL '5 hours'),
(5,  2, 3,  63.20,  2.00,   65.20, 'FAILED',    NOW() - INTERVAL '4 hours'),
(6,  3, 4, 950.00, 28.50,  978.50, 'PENDING',   NOW() - INTERVAL '26 hours'),
-- older transfers (previous months)
(7,  2, 3, 180.00,  5.40,  185.40, 'PAID',      NOW() - INTERVAL '40 days'),
(8,  3, 4, 320.50,  9.62,  330.12, 'CANCELLED', NOW() - INTERVAL '45 days'),
(9,  1, 2, 275.00,  8.25,  283.25, 'PAID',      NOW() - INTERVAL '50 days'),
(10, 3, 4,  10.00,  2.00,   12.00, 'FAILED',    NOW() - INTERVAL '55 days'),
(11, 2, 3, 1000.00, 30.00, 1030.00, 'PENDING',  NOW() - INTERVAL '35 days');

-- We inserted explicit ids, so move each identity sequence past them.
-- Without this, the first POST /transfers would fail with a duplicate key.
SELECT setval(pg_get_serial_sequence('customers',  'id'), (SELECT MAX(id) FROM customers));
SELECT setval(pg_get_serial_sequence('recipients', 'id'), (SELECT MAX(id) FROM recipients));
SELECT setval(pg_get_serial_sequence('transfers',  'id'), (SELECT MAX(id) FROM transfers));
