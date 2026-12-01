-- Tài khoản đăng nhập của ứng dụng, chỉ mang vai trò cafe_app.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '${app_user}') THEN
    EXECUTE format('CREATE ROLE %I LOGIN', '${app_user}');
  END IF;
  EXECUTE format('ALTER ROLE %I LOGIN PASSWORD %L', '${app_user}', '${app_password}');
  EXECUTE format('GRANT cafe_app TO %I', '${app_user}');
  EXECUTE format('REVOKE ALL ON %I FROM cafe_app', 'flyway_schema_history');
END $$;
