ALTER TABLE customers ADD COLUMN password_changed_at timestamptz;

GRANT SELECT, UPDATE ON customers TO cafe_app;
