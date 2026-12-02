-- Existing password accounts are already activated; their email is not assumed verified.
ALTER TABLE customers
  ADD COLUMN email_verified_at timestamptz,
  ADD COLUMN registered_by bigint REFERENCES employees(id),
  ADD COLUMN activated_at timestamptz;

UPDATE customers SET activated_at = created_at WHERE password_hash IS NOT NULL;

ALTER TABLE otp_codes ADD COLUMN email text;
ALTER TABLE otp_codes ADD COLUMN registration_name text;
ALTER TABLE otp_codes ADD COLUMN registration_password_hash text;
ALTER TABLE otp_codes DROP CONSTRAINT otp_codes_purpose_check;
ALTER TABLE otp_codes ADD CONSTRAINT otp_codes_purpose_check
  CHECK (purpose IN ('LOGIN', 'REGISTER', 'RESET_PASSWORD', 'ACTIVATE'));
CREATE INDEX otp_codes_email_created_at_idx ON otp_codes (lower(email), created_at DESC);

-- audit_row removes password_hash before recording customer changes.
CREATE TRIGGER t_audit AFTER INSERT OR UPDATE OR DELETE ON customers
  FOR EACH ROW EXECUTE FUNCTION audit_row();

GRANT SELECT, INSERT, UPDATE ON customers, otp_codes TO cafe_app;
