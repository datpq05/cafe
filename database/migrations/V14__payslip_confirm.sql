-- Lương: cho phép nhân viên xác nhận phiếu lương của chính mình sau khi kỳ đã chốt mà không mở khóa sửa bảng lương.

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
  WHERE id = CASE WHEN TG_OP = 'DELETE' THEN OLD.period_id ELSE NEW.period_id END FOR SHARE;

  IF TG_OP = 'UPDATE'
     AND current_setting('app.confirming_payslip', true) = '1'
     AND st IN ('FINALIZED', 'PAID')
     AND OLD.confirmed_at IS NULL
     AND NEW.confirmed_at IS NOT NULL
     AND (NEW.period_id, NEW.employee_id, NEW.worked_days, NEW.worked_hours, NEW.base_pay,
          NEW.overtime_pay, NEW.allowance, NEW.bonus, NEW.short_time, NEW.insurance,
          NEW.income_tax, NEW.advance, NEW.employer_insurance)
         IS NOT DISTINCT FROM
         (OLD.period_id, OLD.employee_id, OLD.worked_days, OLD.worked_hours, OLD.base_pay,
          OLD.overtime_pay, OLD.allowance, OLD.bonus, OLD.short_time, OLD.insurance,
          OLD.income_tax, OLD.advance, OLD.employer_insurance) THEN
    RETURN NEW;
  END IF;

  IF st <> 'DRAFT' THEN PERFORM fail('PAYROLL_LOCKED', 'kỳ lương đã chốt'); END IF;
  IF TG_OP = 'UPDATE' AND NEW.period_id <> OLD.period_id THEN PERFORM fail('PAYROLL_LOCKED', 'không chuyển kỳ'); END IF;
  IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
  RETURN NEW;
END $$;

CREATE FUNCTION confirm_payslip(p_id bigint) RETURNS timestamptz
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, pg_temp AS $$
DECLARE
  emp bigint := current_employee_id();
  row_emp bigint;
  period_st text;
  confirmed timestamptz;
BEGIN
  IF emp IS NULL THEN
    PERFORM fail('PERMISSION_DENIED', 'cần đăng nhập nhân viên');
  END IF;
  SELECT ps.employee_id, pp.status, ps.confirmed_at
    INTO row_emp, period_st, confirmed
  FROM payslips ps
  JOIN payroll_periods pp ON pp.id = ps.period_id
  WHERE ps.id = p_id
  FOR UPDATE OF ps;

  IF row_emp IS NULL OR row_emp <> emp THEN
    PERFORM fail('PAYSLIP_NOT_FOUND', 'không tìm thấy phiếu lương');
  END IF;
  IF period_st NOT IN ('FINALIZED', 'PAID') THEN
    PERFORM fail('PAYROLL_LOCKED', 'chỉ xác nhận phiếu của kỳ đã chốt');
  END IF;
  IF confirmed IS NOT NULL THEN
    RETURN confirmed;
  END IF;

  PERFORM set_config('app.confirming_payslip', '1', true);
  UPDATE payslips SET confirmed_at = now() WHERE id = p_id RETURNING confirmed_at INTO confirmed;
  PERFORM set_config('app.confirming_payslip', '0', true);
  RETURN confirmed;
END $$;

GRANT EXECUTE ON FUNCTION confirm_payslip(bigint) TO cafe_app;
