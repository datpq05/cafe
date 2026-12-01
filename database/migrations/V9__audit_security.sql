-- Nhật ký thao tác, vai trò ứng dụng và giới hạn xem lương.
CREATE TABLE audit_log (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  employee_id bigint,
  action      text NOT NULL,
  module      text NOT NULL,
  record_id   text,
  old_value   jsonb,
  new_value   jsonb,
  ip          inet,
  device      text,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON audit_log (module, record_id);
CREATE INDEX ON audit_log (created_at DESC);
CREATE TRIGGER t_append_only BEFORE UPDATE OR DELETE ON audit_log FOR EACH ROW EXECUTE FUNCTION forbid_change();
CREATE TRIGGER t_no_truncate BEFORE TRUNCATE ON audit_log FOR EACH STATEMENT EXECUTE FUNCTION forbid_change();

-- Ghi phần thay đổi, bỏ bản băm mật khẩu và PIN.
CREATE FUNCTION audit_row() RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, pg_temp AS $$
DECLARE o jsonb; n jsonb; oldv jsonb; newv jsonb; secret text[] := ARRAY['password_hash', 'pin_hash', 'updated_at'];
BEGIN
  IF TG_OP <> 'INSERT' THEN o := to_jsonb(OLD) - secret; END IF;
  IF TG_OP <> 'DELETE' THEN n := to_jsonb(NEW) - secret; END IF;
  IF TG_OP = 'UPDATE' THEN
    SELECT jsonb_object_agg(key, o -> key), jsonb_object_agg(key, n -> key) INTO oldv, newv
    FROM jsonb_object_keys(n) key WHERE o -> key IS DISTINCT FROM n -> key;
    IF newv IS NULL THEN RETURN NULL; END IF;
  ELSE oldv := o; newv := n; END IF;
  INSERT INTO audit_log (employee_id, action, module, record_id, old_value, new_value, ip, device)
  VALUES (current_employee_id(), TG_OP, TG_TABLE_NAME, coalesce(n ->> 'id', o ->> 'id', n ->> 'key', o ->> 'key'), oldv, newv,
          nullif(current_setting('app.ip', true), '')::inet, nullif(current_setting('app.device', true), ''));
  RETURN NULL;
END $$;

DO $$
DECLARE t text;
BEGIN
  FOREACH t IN ARRAY ARRAY['settings', 'employees', 'employee_roles', 'role_permissions', 'products', 'product_variants', 'option_values',
    'recipe_items', 'promotions', 'orders', 'order_discounts', 'payments', 'payment_refunds', 'points_ledger', 'stock_documents',
    'cash_shifts', 'cash_transactions', 'shift_assignments', 'attendances', 'compensations', 'payroll_periods', 'payslips', 'einvoices'] LOOP
    EXECUTE format('CREATE TRIGGER t_audit AFTER INSERT OR UPDATE OR DELETE ON %I FOR EACH ROW EXECUTE FUNCTION audit_row()', t);
  END LOOP;
END $$;

-- Vai trò cho backend. Người vận hành tạo tài khoản đăng nhập riêng rồi GRANT cafe_app cho tài khoản đó.
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'cafe_app') THEN CREATE ROLE cafe_app NOLOGIN; END IF;
END $$;
GRANT USAGE ON SCHEMA public TO cafe_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO cafe_app;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA public TO cafe_app;
REVOKE INSERT, UPDATE, DELETE ON audit_log FROM cafe_app;
REVOKE UPDATE, DELETE ON stock_movements, points_ledger, payment_refunds, cash_transactions, order_status_history FROM cafe_app;
REVOKE DELETE ON orders, payments, employees, customers, attendances, cash_shifts, einvoices FROM cafe_app;

-- Lương chỉ người có quyền và chính nhân viên đó xem được.
CREATE FUNCTION can_see_pay(emp bigint) RETURNS boolean LANGUAGE sql STABLE AS $$
  SELECT coalesce(emp = current_employee_id(), false) OR has_permission(current_employee_id(), 'PAYROLL_VIEW')
$$;
CREATE FUNCTION can_edit_pay() RETURNS boolean LANGUAGE sql STABLE AS $$ SELECT has_permission(current_employee_id(), 'PAYROLL_FINALIZE') $$;

ALTER TABLE payslips ENABLE ROW LEVEL SECURITY;
ALTER TABLE compensations ENABLE ROW LEVEL SECURITY;
CREATE POLICY pay_read ON payslips FOR SELECT TO cafe_app USING (can_see_pay(employee_id));
CREATE POLICY pay_insert ON payslips FOR INSERT TO cafe_app WITH CHECK (can_edit_pay());
CREATE POLICY pay_update ON payslips FOR UPDATE TO cafe_app USING (can_edit_pay()) WITH CHECK (can_edit_pay());
CREATE POLICY pay_delete ON payslips FOR DELETE TO cafe_app USING (can_edit_pay());
CREATE POLICY pay_read ON compensations FOR SELECT TO cafe_app USING (can_see_pay(employee_id));
CREATE POLICY pay_insert ON compensations FOR INSERT TO cafe_app WITH CHECK (can_edit_pay());
CREATE POLICY pay_update ON compensations FOR UPDATE TO cafe_app USING (can_edit_pay()) WITH CHECK (can_edit_pay());
CREATE POLICY pay_delete ON compensations FOR DELETE TO cafe_app USING (can_edit_pay());

ALTER TABLE cash_transactions ENABLE ROW LEVEL SECURITY;
CREATE POLICY pay_read ON cash_transactions FOR SELECT TO cafe_app USING (employee_id IS NULL OR can_see_pay(employee_id));
CREATE POLICY pay_insert ON cash_transactions FOR INSERT TO cafe_app WITH CHECK (true);

-- Nhật ký chứa giá trị lương và mức lương, áp dụng cùng giới hạn.
ALTER TABLE audit_log ENABLE ROW LEVEL SECURITY;
CREATE POLICY audit_read ON audit_log FOR SELECT TO cafe_app
  USING ((module NOT IN ('payslips', 'compensations')
          AND NOT (module = 'cash_transactions' AND new_value ->> 'employee_id' IS NOT NULL)) OR has_permission(current_employee_id(), 'PAYROLL_VIEW'));

-- View lãi lỗ chạy bằng quyền người sở hữu nên phải tự kiểm tra quyền xem báo cáo.
ALTER VIEW v_profit_monthly SET (security_barrier = true);
REVOKE ALL ON v_profit_monthly FROM cafe_app;
CREATE VIEW v_profit_report WITH (security_barrier = true) AS
  SELECT * FROM v_profit_monthly WHERE has_permission(current_employee_id(), 'REPORT_VIEW');
GRANT SELECT ON v_profit_report TO cafe_app;
