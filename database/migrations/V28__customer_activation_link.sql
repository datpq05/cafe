ALTER TABLE otp_codes DROP CONSTRAINT otp_codes_purpose_check;
ALTER TABLE otp_codes ADD CONSTRAINT otp_codes_purpose_check
  CHECK (purpose IN ('LOGIN', 'REGISTER', 'RESET_PASSWORD', 'ACTIVATE', 'ACTIVATE_LINK'));
GRANT SELECT, INSERT, UPDATE ON otp_codes TO cafe_app;
