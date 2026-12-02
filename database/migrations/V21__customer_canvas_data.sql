-- Các cấu hình giờ mở cửa, order.prep_minutes và loyalty.vnd_per_point đã có ở V1.
ALTER TABLE orders ADD COLUMN cup_name text CHECK (char_length(cup_name) <= 100);
ALTER TABLE customers ADD COLUMN invoice_email text;
ALTER TABLE einvoices ADD COLUMN buyer_address text;
GRANT SELECT, INSERT, UPDATE ON orders, customers, einvoices TO cafe_app;
