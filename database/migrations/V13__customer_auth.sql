-- Khách hàng: khóa đăng nhập khi sai mật khẩu nhiều lần và IP yêu cầu OTP.

ALTER TABLE otp_codes
  ADD COLUMN request_ip inet;

ALTER TABLE customers
  ADD COLUMN failed_logins int NOT NULL DEFAULT 0 CHECK (failed_logins >= 0),
  ADD COLUMN login_locked_until timestamptz,
  ADD COLUMN last_failed_login_at timestamptz;

GRANT SELECT, INSERT, UPDATE ON customers TO cafe_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON otp_codes TO cafe_app;
