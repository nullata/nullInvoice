-- Made-up data for trying the app out locally. Nothing here is real.
--
-- Load it into a database with no templates, suppliers, clients or invoices,
-- after the app has started once and created the tables:
--   mysql -u USER -p DB_NAME < nullInvoice/src/test/resources/seed-test-data.sql
--
-- It uses fixed ids, so it fails on a database that already has these rows, and
-- the transaction leaves that database unchanged.
-- It has no login or API key: create the admin user at /setup.
-- SeedTestDataTest loads this file, so keep it valid for both MariaDB and H2.

BEGIN;

INSERT INTO invoice_templates (id, name, html, is_default, created_at, updated_at) VALUES
(1, 'Seed template', '<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" lang="en">
<head>
<meta charset="utf-8" />
<title>Invoice {{invoiceNumber}}</title>
<style>
body { font-family: "DejaVu Sans", Arial, sans-serif; color: #1f2933; margin: 40px; font-size: 12px; }
table { width: 100%; border-collapse: collapse; margin: 24px 0; }
th, td { border-bottom: 1px solid #e5e7eb; padding: 8px 4px; text-align: left; }
</style>
</head>
<body>
<h1>Invoice {{invoiceNumber}}</h1>
<div><strong>Issue Date:</strong> {{issueDate}}</div>
{{dueDateRow}}
<p><strong>From:</strong> {{supplierName}}, {{supplierAddressLine1}}, {{supplierCityRegionPostal}}, {{supplierCountry}}</p>
<p><strong>To:</strong> {{clientName}}, {{clientAddressLine1}}, {{clientCityRegionPostal}}, {{clientCountry}}</p>
<table>
<thead><tr><th>#</th><th>Description</th><th>Qty</th><th>Unit Price</th><th>Discount</th><th>TAX %</th><th>Tax</th><th>Line Total</th></tr></thead>
<tbody>{{itemsRows}}</tbody>
</table>
<div>Subtotal: {{subtotal}}</div>
<div>Tax: {{taxTotal}}</div>
<div><strong>Total: {{total}}</strong></div>
{{notesSection}}
</body>
</html>', 1, '2026-10-01 09:00:00', '2026-10-01 09:00:00');

INSERT INTO parties (id, role, name, tax_id, address_line1, city, postal_code, country, email, phone,
    locale_code, locale_language, locale_country, date_pattern, currency_code, default_tax_rate,
    invoice_start_number, invoice_prefix, invoice_number_digits, last_invoice_number, default_template_id,
    deleted, created_at, updated_at) VALUES
(1, 'SUPPLIER', 'Example Supplies Ltd', 'TEST-S-001', '1 Sample Street', 'Exampleville', '00001', 'Testland', 'supplies@example.com', '555-0101',
    'en-IE', 'en', 'IE', 'yyyy-MM-dd', 'EUR', 0.2000, 1, 'INV-', 5, 5, 1, 0, '2026-10-01 09:00:00', '2026-10-01 09:00:00'),
(2, 'SUPPLIER', 'Demo Services Inc', 'TEST-S-002', '2 Placeholder Avenue', 'Demo City', '00002', 'Testland', 'services@example.com', '555-0102',
    'en-IE', 'en', 'IE', 'yyyy-MM-dd', 'EUR', 0.1000, 1, 'DEMO-', 4, 2, 1, 0, '2026-10-01 09:00:00', '2026-10-01 09:00:00');

INSERT INTO parties (id, role, name, tax_id, address_line1, city, postal_code, country, email, phone,
    deleted, created_at, updated_at) VALUES
(3, 'CLIENT', 'Test Client One', 'TEST-C-001', '10 Fictional Road', 'Exampleville', '00010', 'Testland', 'client.one@example.com', '555-0110', 0, '2026-10-01 09:00:00', '2026-10-01 09:00:00'),
(4, 'CLIENT', 'Test Client Two', 'TEST-C-002', '20 Imaginary Lane', 'Demo City', '00020', 'Testland', 'client.two@example.com', '555-0120', 0, '2026-10-01 09:00:00', '2026-10-01 09:00:00'),
(5, 'CLIENT', 'Test Client Three', 'TEST-C-003', '30 Nowhere Square', 'Mocktown', '00030', 'Testland', 'client.three@example.com', '555-0130', 0, '2026-10-01 09:00:00', '2026-10-01 09:00:00');

-- INV-00001  issued normally, no status history
-- INV-00002  unpaid
-- INV-00003  unpaid and overdue
-- INV-00004  paid, multi-line comment
-- INV-00005  paid, no comment and no user
-- DEMO-0001  unpaid
-- DEMO-0002  paid, comment contains HTML that must show as plain text
INSERT INTO invoices (id, template_id, supplier_party_id, client_party_id, invoice_number, invoice_number_int,
    issue_date, due_date, locale_code, currency_code, status,
    supplier_name, supplier_address_line1, supplier_city, supplier_country,
    client_name, client_address_line1, client_city, client_country,
    subtotal, tax_total, total, notes, created_at, updated_at) VALUES
(1, 1, 1, 3, 'INV-00001', 1, '2026-10-05', NULL,         'en-IE', 'EUR', 'issued', '', '', '', '', '', '', '', '', 100.00, 20.00, 120.00, NULL, '2026-10-05 10:00:00', '2026-10-05 10:00:00'),
(2, 1, 1, 4, 'INV-00002', 2, '2026-12-15', '2027-12-31', 'en-IE', 'EUR', 'unpaid', '', '', '', '', '', '', '', '', 290.00, 58.00, 348.00, 'Seed data, not a real invoice.', '2026-12-15 11:30:00', '2026-12-15 11:30:00'),
(3, 1, 1, 5, 'INV-00003', 3, '2026-10-10', '2026-11-10', 'en-IE', 'EUR', 'unpaid', '', '', '', '', '', '', '', '', 75.00, 15.00, 90.00, NULL, '2026-10-10 09:15:00', '2026-10-10 09:15:00'),
(4, 1, 1, 3, 'INV-00004', 4, '2026-11-02', '2026-12-02', 'en-IE', 'EUR', 'issued', '', '', '', '', '', '', '', '', 500.00, 100.00, 600.00, NULL, '2026-11-02 14:00:00', '2026-11-20 16:45:00'),
(5, 1, 1, 4, 'INV-00005', 5, '2026-11-05', '2026-12-05', 'en-IE', 'EUR', 'issued', '', '', '', '', '', '', '', '', 60.00, 12.00, 72.00, NULL, '2026-11-05 08:20:00', '2026-11-25 12:00:00'),
(6, 1, 2, 5, 'DEMO-0001', 1, '2026-12-18', '2027-12-31', 'en-IE', 'EUR', 'unpaid', '', '', '', '', '', '', '', '', 200.00, 20.00, 220.00, NULL, '2026-12-18 15:10:00', '2026-12-18 15:10:00'),
(7, 1, 2, 3, 'DEMO-0002', 2, '2026-11-12', '2026-12-12', 'en-IE', 'EUR', 'issued', '', '', '', '', '', '', '', '', 80.00, 8.00, 88.00, NULL, '2026-11-12 13:00:00', '2026-12-01 09:30:00');

-- Copy the supplier and client details onto the invoices, as the app does.
UPDATE invoices SET
    supplier_name = (SELECT p.name FROM parties p WHERE p.id = supplier_party_id),
    supplier_tax_id = (SELECT p.tax_id FROM parties p WHERE p.id = supplier_party_id),
    supplier_address_line1 = (SELECT p.address_line1 FROM parties p WHERE p.id = supplier_party_id),
    supplier_city = (SELECT p.city FROM parties p WHERE p.id = supplier_party_id),
    supplier_postal_code = (SELECT p.postal_code FROM parties p WHERE p.id = supplier_party_id),
    supplier_country = (SELECT p.country FROM parties p WHERE p.id = supplier_party_id),
    supplier_email = (SELECT p.email FROM parties p WHERE p.id = supplier_party_id),
    supplier_phone = (SELECT p.phone FROM parties p WHERE p.id = supplier_party_id),
    client_name = (SELECT p.name FROM parties p WHERE p.id = client_party_id),
    client_tax_id = (SELECT p.tax_id FROM parties p WHERE p.id = client_party_id),
    client_address_line1 = (SELECT p.address_line1 FROM parties p WHERE p.id = client_party_id),
    client_city = (SELECT p.city FROM parties p WHERE p.id = client_party_id),
    client_postal_code = (SELECT p.postal_code FROM parties p WHERE p.id = client_party_id),
    client_country = (SELECT p.country FROM parties p WHERE p.id = client_party_id),
    client_email = (SELECT p.email FROM parties p WHERE p.id = client_party_id),
    client_phone = (SELECT p.phone FROM parties p WHERE p.id = client_party_id),
    updated_at = updated_at
WHERE id BETWEEN 1 AND 7;

INSERT INTO invoice_items (id, invoice_id, line_number, description, quantity, unit_price, discount, tax_rate,
    line_subtotal, line_tax, line_total, created_at) VALUES
(1, 1, 1, 'Sample consulting',   1.000, 100.00,  0.00, 0.20, 100.00,  20.00, 120.00, '2026-10-05 10:00:00'),
(2, 2, 1, 'Sample widgets',     10.000,  25.00, 10.00, 0.20, 240.00,  48.00, 288.00, '2026-12-15 11:30:00'),
(3, 2, 2, 'Sample delivery',     1.000,  50.00,  0.00, 0.20,  50.00,  10.00,  60.00, '2026-12-15 11:30:00'),
(4, 3, 1, 'Sample repair',       1.500,  50.00,  0.00, 0.20,  75.00,  15.00,  90.00, '2026-10-10 09:15:00'),
(5, 4, 1, 'Sample project work', 5.000, 100.00,  0.00, 0.20, 500.00, 100.00, 600.00, '2026-11-02 14:00:00'),
(6, 5, 1, 'Sample stickers',    30.000,   2.00,  0.00, 0.20,  60.00,  12.00,  72.00, '2026-11-05 08:20:00'),
(7, 6, 1, 'Sample subscription', 2.000, 100.00,  0.00, 0.10, 200.00,  20.00, 220.00, '2026-12-18 15:10:00'),
(8, 7, 1, 'Sample training',     1.000,  80.00,  0.00, 0.10,  80.00,   8.00,  88.00, '2026-11-12 13:00:00');

INSERT INTO invoice_status_history (id, invoice_id, from_status, to_status, comment, changed_by, created_at) VALUES
(1, 4, 'unpaid', 'issued', 'Paid by bank transfer.
Reference: TEST-REF-0001
Checked against the sample statement.', 'testuser', '2026-11-20 16:45:00'),
(2, 5, 'unpaid', 'issued', NULL, NULL, '2026-11-25 12:00:00'),
(3, 7, 'unpaid', 'issued', 'This <b>tag</b> should show as plain text.', 'testuser', '2026-12-01 09:30:00');

-- Fill in the stored HTML that the invoice preview and PDF use.
UPDATE invoices SET
    invoice_html = REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
        REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
        (SELECT t.html FROM invoice_templates t WHERE t.id = template_id),
        '{{invoiceNumber}}', invoice_number),
        '{{issueDate}}', CAST(issue_date AS CHAR(10))),
        '{{dueDateRow}}', COALESCE(CONCAT('<div><strong>Due Date:</strong> ', CAST(due_date AS CHAR(10)), '</div>'), '')),
        '{{supplierName}}', supplier_name),
        '{{supplierAddressLine1}}', supplier_address_line1),
        '{{supplierCityRegionPostal}}', CONCAT(supplier_city, ' ', supplier_postal_code)),
        '{{supplierCountry}}', supplier_country),
        '{{clientName}}', client_name),
        '{{clientAddressLine1}}', client_address_line1),
        '{{clientCityRegionPostal}}', CONCAT(client_city, ' ', client_postal_code)),
        '{{clientCountry}}', client_country),
        '{{itemsRows}}', (SELECT GROUP_CONCAT(CONCAT(
            '<tr><td>', l.line_number, '</td><td>', l.description, '</td><td>', l.quantity,
            '</td><td>&#8364;', l.unit_price, '</td><td>&#8364;', l.discount,
            '</td><td>', CAST(l.tax_rate * 100 AS DECIMAL(5,2)), '%</td><td>&#8364;', l.line_tax,
            '</td><td>&#8364;', l.line_total, '</td></tr>') ORDER BY l.line_number SEPARATOR '')
            FROM invoice_items l WHERE l.invoice_id = invoices.id)),
        '{{subtotal}}', CONCAT('&#8364;', subtotal)),
        '{{taxTotal}}', CONCAT('&#8364;', tax_total)),
        '{{total}}', CONCAT('&#8364;', total)),
        '{{notesSection}}', COALESCE(CONCAT('<div class="notes"><strong>Notes:</strong> ', notes, '</div>'), '')),
    updated_at = updated_at
WHERE id BETWEEN 1 AND 7;

COMMIT;
