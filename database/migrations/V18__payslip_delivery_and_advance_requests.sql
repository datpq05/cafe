ALTER TABLE payslips ADD COLUMN sent_at timestamptz;

-- Giữ các ràng buộc V14; sau khi chốt chỉ cho ghi metadata gửi/xác nhận một lần.
CREATE OR REPLACE FUNCTION payroll_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE st text;
BEGIN
  IF TG_TABLE_NAME = 'payroll_periods' THEN
    IF TG_OP = 'INSERT' THEN
      IF NEW.status <> 'DRAFT' THEN PERFORM fail('PAYROLL_LOCKED', 'kỳ lương mới phải là nháp'); END IF;
      RETURN NEW;
    END IF;
    IF TG_OP = 'DELETE' THEN
      IF OLD.status <> 'DRAFT' THEN PERFORM fail('PAYROLL_LOCKED', 'kỳ lương đã chốt'); END IF;
      RETURN OLD;
    END IF;
    IF OLD.status = 'PAID' THEN PERFORM fail('PAYROLL_LOCKED', 'kỳ lương đã trả'); END IF;
    IF OLD.status = 'FINALIZED' AND (NEW.status <> 'PAID' OR NEW.period_month <> OLD.period_month) THEN
      PERFORM fail('PAYROLL_LOCKED', 'kỳ lương đã chốt');
    END IF;
    IF OLD.status = 'DRAFT' AND NEW.status = 'PAID' THEN PERFORM fail('PAYROLL_LOCKED', 'phải chốt trước khi trả'); END IF;
    IF OLD.status = 'DRAFT' AND NEW.status = 'FINALIZED' THEN
      PERFORM require_permission(NEW.finalized_by, 'PAYROLL_FINALIZE');
      NEW.finalized_at := now();
    END IF;
    RETURN NEW;
  END IF;

  SELECT status INTO st FROM payroll_periods
  WHERE id = CASE WHEN TG_OP = 'INSERT' THEN NEW.period_id ELSE OLD.period_id END FOR SHARE;

  IF TG_OP = 'UPDATE'
     AND st IN ('FINALIZED', 'PAID')
     AND (NEW.id, NEW.period_id, NEW.employee_id, NEW.worked_days, NEW.worked_hours, NEW.base_pay,
          NEW.overtime_pay, NEW.allowance, NEW.bonus, NEW.short_time, NEW.insurance,
          NEW.income_tax, NEW.advance, NEW.employer_insurance)
         IS NOT DISTINCT FROM
         (OLD.id, OLD.period_id, OLD.employee_id, OLD.worked_days, OLD.worked_hours, OLD.base_pay,
          OLD.overtime_pay, OLD.allowance, OLD.bonus, OLD.short_time, OLD.insurance,
          OLD.income_tax, OLD.advance, OLD.employer_insurance) THEN
    IF OLD.sent_at IS NULL AND NEW.sent_at IS NOT NULL
       AND NEW.confirmed_at IS NOT DISTINCT FROM OLD.confirmed_at THEN
      RETURN NEW;
    END IF;
    IF current_setting('app.confirming_payslip', true) = '1'
       AND OLD.sent_at IS NOT NULL AND NEW.sent_at = OLD.sent_at
       AND OLD.confirmed_at IS NULL AND NEW.confirmed_at IS NOT NULL THEN
      RETURN NEW;
    END IF;
  END IF;

  IF st <> 'DRAFT' THEN PERFORM fail('PAYROLL_LOCKED', 'kỳ lương đã chốt'); END IF;
  IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
  IF TG_OP = 'UPDATE' AND NEW.period_id <> OLD.period_id THEN PERFORM fail('PAYROLL_LOCKED', 'không chuyển kỳ'); END IF;
  IF NEW.sent_at IS NOT NULL THEN PERFORM fail('PAYROLL_LOCKED', 'chỉ gửi phiếu của kỳ đã chốt'); END IF;
  RETURN NEW;
END $$;

-- Phiếu từng được nhân viên xác nhận đã được nhận trước khi có chức năng gửi.
UPDATE payslips ps SET sent_at = ps.confirmed_at
FROM payroll_periods pp
WHERE pp.id = ps.period_id AND pp.status IN ('FINALIZED', 'PAID') AND ps.confirmed_at IS NOT NULL;

CREATE TABLE advance_requests (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  employee_id bigint NOT NULL REFERENCES employees,
  amount bigint NOT NULL CHECK (amount > 0),
  reason text NOT NULL CHECK (char_length(btrim(reason)) BETWEEN 1 AND 500),
  status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
  created_at timestamptz NOT NULL DEFAULT now(),
  reviewed_by bigint REFERENCES employees,
  reviewed_at timestamptz,
  rejection_reason text CHECK (char_length(btrim(rejection_reason)) BETWEEN 1 AND 500),
  cash_transaction_id bigint UNIQUE REFERENCES cash_transactions,
  CHECK (
    (status = 'PENDING' AND reviewed_by IS NULL AND reviewed_at IS NULL
      AND rejection_reason IS NULL AND cash_transaction_id IS NULL)
    OR (status = 'APPROVED' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
      AND rejection_reason IS NULL AND cash_transaction_id IS NOT NULL)
    OR (status = 'REJECTED' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
      AND rejection_reason IS NOT NULL AND cash_transaction_id IS NULL)
  )
);

CREATE INDEX ON advance_requests (employee_id, id DESC);
CREATE INDEX ON advance_requests (status, id DESC);
CREATE TRIGGER t_audit AFTER INSERT OR UPDATE ON advance_requests FOR EACH ROW EXECUTE FUNCTION audit_row();

CREATE FUNCTION guard_advance_decision() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF OLD.status <> 'PENDING' THEN
    PERFORM fail('ADVANCE_REQUEST_DECIDED', 'yêu cầu tạm ứng đã được xử lý');
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE UPDATE ON advance_requests FOR EACH ROW EXECUTE FUNCTION guard_advance_decision();

GRANT SELECT, INSERT ON advance_requests TO cafe_app;
GRANT UPDATE (status, reviewed_by, reviewed_at, rejection_reason, cash_transaction_id) ON advance_requests TO cafe_app;
GRANT USAGE ON SEQUENCE advance_requests_id_seq TO cafe_app;
ALTER TABLE advance_requests ENABLE ROW LEVEL SECURITY;
CREATE POLICY advance_read ON advance_requests FOR SELECT TO cafe_app
  USING (employee_id = current_employee_id() OR can_edit_pay());
CREATE POLICY advance_insert ON advance_requests FOR INSERT TO cafe_app
  WITH CHECK (employee_id = current_employee_id() AND status = 'PENDING');
CREATE POLICY advance_review ON advance_requests FOR UPDATE TO cafe_app
  USING (can_edit_pay())
  WITH CHECK (can_edit_pay() AND status IN ('APPROVED', 'REJECTED') AND reviewed_by = current_employee_id());

-- Yêu cầu tạm ứng chứa dữ liệu lương; giới hạn nhật ký như phiếu lương.
ALTER POLICY audit_read ON audit_log
  USING ((module NOT IN ('payslips', 'compensations', 'advance_requests')
          AND NOT (module = 'cash_transactions' AND new_value ->> 'employee_id' IS NOT NULL))
          OR has_permission(current_employee_id(), 'PAYROLL_VIEW'));

INSERT INTO settings (key, value, description) VALUES
  ('payroll.advance_request_max_vnd', '1000000', 'Số tiền tối đa cho mỗi yêu cầu tạm ứng của nhân viên, VND');
