\o /dev/null
BEGIN;
DO $$
DECLARE
  p bigint;
  ps bigint;
  e1 bigint := t_emp('NV03');
  e2 bigint := t_emp('NV04');
  owner_id bigint := t_emp('NV01');
  c_at timestamptz;
BEGIN
  PERFORM set_config('app.employee_id', owner_id::text, true);
  INSERT INTO payroll_periods (period_month) VALUES ('2026-10-01') RETURNING id INTO p;
  INSERT INTO payslips (period_id, employee_id, base_pay) VALUES (p, e1, 5000000) RETURNING id INTO ps;

  -- Kỳ DRAFT chưa chốt thì không xác nhận được
  PERFORM set_config('app.employee_id', e1::text, true);
  PERFORM t_rejects('chưa chốt không xác nhận được', format('SELECT confirm_payslip(%s)', ps), 'PAYROLL_LOCKED');

  -- Chủ quán chốt kỳ lương
  PERFORM set_config('app.employee_id', owner_id::text, true);
  UPDATE payroll_periods SET status = 'FINALIZED', finalized_by = owner_id WHERE id = p;

  -- Sửa trực tiếp confirmed_at vẫn bị trigger chặn
  PERFORM t_rejects('sửa trực tiếp confirmed_at vẫn bị chặn', format('UPDATE payslips SET confirmed_at = now() WHERE id = %s', ps), 'PAYROLL_LOCKED');

  -- Nhân viên khác xác nhận hộ bị từ chối
  PERFORM set_config('app.employee_id', e2::text, true);
  PERFORM t_rejects('người khác xác nhận bị từ chối', format('SELECT confirm_payslip(%s)', ps), 'PAYSLIP_NOT_FOUND');

  -- Đúng nhân viên tự xác nhận qua hàm confirm_payslip thành công
  PERFORM set_config('app.employee_id', e1::text, true);
  c_at := confirm_payslip(ps);
  PERFORM t_ok('đã đặt confirmed_at', c_at IS NOT NULL);
  PERFORM t_eq('lưu confirmed_at', (SELECT confirmed_at FROM payslips WHERE id = ps), c_at);
END $$;
ROLLBACK;
