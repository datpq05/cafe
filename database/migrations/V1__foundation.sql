-- Nền tảng: cài đặt, nhân viên, vai trò, quyền và các hàm dùng chung.
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- Người đang thao tác. Backend gọi: SELECT set_config('app.employee_id', '1', true);
CREATE FUNCTION current_employee_id() RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT nullif(current_setting('app.employee_id', true), '')::bigint $$;

CREATE FUNCTION business_date(ts timestamptz DEFAULT now()) RETURNS date
LANGUAGE sql STABLE AS $$ SELECT (ts AT TIME ZONE 'Asia/Ho_Chi_Minh')::date $$;

-- Lỗi nghiệp vụ luôn có dạng MÃ_LỖI: diễn giải, để backend đọc phần mã.
CREATE FUNCTION fail(code text, detail text) RETURNS void
LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION '%: %', code, detail USING ERRCODE = 'P0001'; END $$;

CREATE FUNCTION touch_updated_at() RETURNS trigger
LANGUAGE plpgsql AS $$ BEGIN NEW.updated_at := now(); RETURN NEW; END $$;

CREATE FUNCTION forbid_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  PERFORM fail('APPEND_ONLY', TG_TABLE_NAME || ' chỉ được thêm, không được ' || TG_OP);
  RETURN NULL;
END $$;

CREATE TABLE settings (
  key         text PRIMARY KEY,
  value       jsonb NOT NULL,
  description text NOT NULL,
  updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER t_touch BEFORE UPDATE ON settings FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

INSERT INTO settings (key, value, description) VALUES
  ('store.name', '"Artisan"', 'Tên quán'),
  ('store.open_time', '"07:00"', 'Giờ mở cửa'),
  ('store.close_time', '"22:00"', 'Giờ đóng cửa'),
  ('order.prep_minutes', '10', 'Thời gian pha dự kiến, phút'),
  ('order.allow_dine_in', 'true', 'Cho bán tại chỗ'),
  ('order.allow_takeaway', 'true', 'Cho bán mang đi'),
  ('loyalty.vnd_per_point', '10000', 'Số tiền chi để được 1 điểm'),
  ('loyalty.vnd_per_point_redeemed', '100', 'Giá trị 1 điểm khi đổi'),
  ('cash.reason_threshold', '10000', 'Lệch két từ mức này phải ghi lý do'),
  ('tax.rate_percent', 'null', 'Thuế suất trên hóa đơn, chờ kế toán xác nhận'),
  ('payroll.insurance_employee_percent', 'null', 'Tỷ lệ bảo hiểm phần nhân viên, phải cấu hình'),
  ('payroll.insurance_employer_percent', 'null', 'Tỷ lệ bảo hiểm phần quán, phải cấu hình'),
  ('payroll.overtime_percent', '150', 'Hệ số tăng ca ngày thường'),
  ('attendance.grace_minutes', '5', 'Số phút trễ được bỏ qua');

CREATE FUNCTION setting_int(k text) RETURNS bigint
LANGUAGE plpgsql STABLE AS $$
DECLARE v jsonb;
BEGIN
  SELECT value INTO v FROM settings WHERE key = k;
  IF v IS NULL OR v = 'null'::jsonb THEN PERFORM fail('SETTING_MISSING', k); END IF;
  RETURN (v #>> '{}')::bigint;
END $$;

CREATE TABLE roles (
  id   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code text NOT NULL UNIQUE,
  name text NOT NULL
);

CREATE TABLE permissions (
  code text PRIMARY KEY,
  name text NOT NULL
);

CREATE TABLE role_permissions (
  role_id         bigint NOT NULL REFERENCES roles ON DELETE CASCADE,
  permission_code text NOT NULL REFERENCES permissions,
  requires_pin    boolean NOT NULL DEFAULT false, -- true: chỉ làm được khi quản lý nhập PIN
  PRIMARY KEY (role_id, permission_code)
);

CREATE TABLE employees (
  id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code            text NOT NULL UNIQUE,
  full_name       text NOT NULL CHECK (btrim(full_name) <> ''),
  phone           text UNIQUE,
  email           text UNIQUE,
  position        text NOT NULL,
  employment_type text NOT NULL CHECK (employment_type IN ('FULL_TIME', 'PART_TIME')),
  status          text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'ON_LEAVE', 'TERMINATED')),
  username        text UNIQUE,
  password_hash   text,
  pin_hash        text,
  has_insurance   boolean NOT NULL DEFAULT false,
  hired_on        date NOT NULL,
  terminated_on   date,
  created_at      timestamptz NOT NULL DEFAULT now(),
  updated_at      timestamptz NOT NULL DEFAULT now(),
  CHECK ((status = 'TERMINATED') = (terminated_on IS NOT NULL)),
  CHECK (terminated_on >= hired_on)
);
CREATE TRIGGER t_touch BEFORE UPDATE ON employees FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

CREATE TABLE employee_roles (
  employee_id bigint NOT NULL REFERENCES employees ON DELETE CASCADE,
  role_id     bigint NOT NULL REFERENCES roles,
  PRIMARY KEY (employee_id, role_id)
);

-- Có toàn quyền với thao tác, không cần PIN của người khác.
CREATE FUNCTION has_permission(emp bigint, perm text) RETURNS boolean
LANGUAGE sql STABLE AS $$
  SELECT EXISTS (
    SELECT 1 FROM employees e
    JOIN employee_roles er ON er.employee_id = e.id
    JOIN role_permissions rp ON rp.role_id = er.role_id
    WHERE e.id = emp AND e.status = 'ACTIVE' AND rp.permission_code = perm AND NOT rp.requires_pin)
$$;

CREATE FUNCTION require_permission(emp bigint, perm text) RETURNS void
LANGUAGE plpgsql STABLE AS $$
BEGIN
  IF emp IS NULL OR NOT has_permission(emp, perm) THEN
    PERFORM fail('PERMISSION_DENIED', 'cần người có quyền ' || perm);
  END IF;
END $$;

INSERT INTO roles (code, name) VALUES
  ('OWNER', 'Chủ quán'), ('MANAGER', 'Quản lý'), ('CASHIER', 'Thu ngân'),
  ('BARISTA', 'Pha chế'), ('SERVER', 'Phục vụ');

INSERT INTO permissions (code, name) VALUES
  ('ORDER_CREATE', 'Tạo đơn'), ('ORDER_PAYMENT', 'Thu tiền'), ('ORDER_CANCEL', 'Hủy món đã gửi pha'),
  ('ORDER_REFUND', 'Hoàn tiền'), ('ORDER_DISCOUNT', 'Giảm giá tay'), ('CASH_SHIFT', 'Mở, chốt ca'),
  ('CASH_APPROVE', 'Duyệt chênh lệch két'), ('KITCHEN_UPDATE', 'Cập nhật trạng thái món'),
  ('STOCK_MANAGE', 'Nhập kho, kiểm kho'), ('STOCK_APPROVE', 'Duyệt phiếu kho'),
  ('PRODUCT_MANAGE', 'Sửa món và giá'), ('SHIFT_MANAGE', 'Xếp ca, duyệt công'),
  ('PAYROLL_VIEW', 'Xem bảng lương'), ('PAYROLL_FINALIZE', 'Chốt bảng lương'),
  ('REPORT_VIEW', 'Xem doanh thu, lãi lỗ'), ('USER_MANAGE', 'Quản lý nhân viên và quyền');

INSERT INTO role_permissions (role_id, permission_code, requires_pin)
SELECT r.id, p.code, v.pin
FROM (VALUES
  ('OWNER', '*', false),
  ('MANAGER', '*', false),
  ('CASHIER', 'ORDER_CREATE', false), ('CASHIER', 'ORDER_PAYMENT', false), ('CASHIER', 'CASH_SHIFT', false),
  ('CASHIER', 'KITCHEN_UPDATE', false), ('CASHIER', 'ORDER_CANCEL', true), ('CASHIER', 'ORDER_REFUND', true),
  ('CASHIER', 'ORDER_DISCOUNT', true),
  ('BARISTA', 'KITCHEN_UPDATE', false), ('BARISTA', 'STOCK_MANAGE', true),
  ('SERVER', 'ORDER_CREATE', false), ('SERVER', 'KITCHEN_UPDATE', false)
) AS v(role, perm, pin)
JOIN roles r ON r.code = v.role
JOIN permissions p ON p.code = v.perm
  OR (v.perm = '*' AND NOT (v.role = 'MANAGER' AND p.code IN ('PAYROLL_VIEW', 'PAYROLL_FINALIZE', 'USER_MANAGE', 'REPORT_VIEW')));

-- Quản lý làm được các thao tác này khi chủ quán nhập PIN.
INSERT INTO role_permissions (role_id, permission_code, requires_pin)
SELECT r.id, p, true FROM roles r, unnest(ARRAY['PAYROLL_VIEW', 'PAYROLL_FINALIZE', 'REPORT_VIEW']) p
WHERE r.code = 'MANAGER';
