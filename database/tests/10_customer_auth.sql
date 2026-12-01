\o /dev/null
BEGIN;
DO $$
DECLARE
  cid bigint;
  oid bigint;
BEGIN
  INSERT INTO customers (full_name, phone, failed_logins)
  VALUES ('Khách OTP', '0901234567', 0)
  RETURNING id INTO cid;

  PERFORM t_rejects('failed_logins âm bị chặn',
    format('UPDATE customers SET failed_logins = -1 WHERE id = %s', cid),
    'check constraint');

  UPDATE customers
  SET failed_logins = 5,
      login_locked_until = now() + interval '5 minutes',
      last_failed_login_at = now()
  WHERE id = cid;
  PERFORM t_eq('khóa đăng nhập khách', (SELECT failed_logins FROM customers WHERE id = cid), 5);

  INSERT INTO otp_codes (phone, code_hash, purpose, expires_at, request_ip)
  VALUES ('0901234567', '$2a$10$dummyhashvaluedummyhashvalue0000000000000000000000000', 'LOGIN', now() + interval '5 minutes', '192.168.1.20'::inet)
  RETURNING id INTO oid;

  PERFORM t_eq('lưu IP OTP', (SELECT host(request_ip) FROM otp_codes WHERE id = oid), '192.168.1.20'::text);
END $$;
ROLLBACK;
