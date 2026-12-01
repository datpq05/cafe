\o /dev/null
BEGIN;
DO $$
DECLARE a bigint; s bigint; p bigint; att bigint; e bigint := t_emp('NV06'); e2 bigint := t_emp('NV08');
BEGIN
  PERFORM set_config('app.employee_id', t_emp('NV02')::text, true);
  -- Ca
  a := assign_shift(e, '2026-12-10', 'C');
  PERFORM t_rejects('ca chồng giờ', format($q$SELECT assign_shift(%s, '2026-12-10', 'T')$q$, e), 'shift_no_overlap');
  PERFORM assign_shift(e, '2026-12-10', 'S'); -- nối tiếp 14:30 không tính chồng
  UPDATE shift_templates SET start_time = '22:30', end_time = '02:00' WHERE code = 'T';
  s := assign_shift(e, '2026-12-11', 'T');
  PERFORM t_eq('ca qua nửa đêm', (SELECT ends_at - starts_at FROM shift_assignments WHERE id = s), interval '3 hours 30 minutes');
  -- Đổi ca
  INSERT INTO shift_swap_requests (assignment_id, requested_by, swap_with) VALUES (a, e, e2) RETURNING id INTO s;
  PERFORM t_rejects('duyệt khi người nhận chưa đồng ý', format($q$UPDATE shift_swap_requests SET status = 'APPROVED', decided_by = t_emp('NV02') WHERE id = %s$q$, s), 'SWAP_INVALID');
  UPDATE shift_swap_requests SET status = 'ACCEPTED' WHERE id = s;
  PERFORM t_rejects('người không có quyền duyệt', format($q$UPDATE shift_swap_requests SET status = 'APPROVED', decided_by = %s WHERE id = %s$q$, e2, s), 'PERMISSION_DENIED');
  UPDATE shift_swap_requests SET status = 'APPROVED', decided_by = t_emp('NV02') WHERE id = s;
  PERFORM t_eq('ca đã chuyển', (SELECT employee_id FROM shift_assignments WHERE id = a), e2);
  -- Chấm công
  INSERT INTO attendances (employee_id, work_date, check_in, method) VALUES (e, '2026-12-10', '2026-12-10 06:30+07', 'PHONE') RETURNING id INTO att;
  PERFORM t_rejects('chấm vào hai lần', format($q$INSERT INTO attendances (employee_id, work_date, check_in, method) VALUES (%s, '2026-12-10', '2026-12-10 07:00+07', 'POS')$q$, e), 'attendance_no_overlap');
  UPDATE attendances SET check_out = '2026-12-10 14:30+07' WHERE id = att;
  PERFORM t_eq('phút làm', (SELECT worked_minutes FROM attendances WHERE id = att), 480);
  PERFORM t_rejects('sửa giờ không lý do', format($q$UPDATE attendances SET check_out = '2026-12-10 15:00+07' WHERE id = %s$q$, att), 'ATTENDANCE_EDIT');
  PERFORM t_rejects('tăng ca không người duyệt', format('UPDATE attendances SET overtime_minutes = 30 WHERE id = %s', att), 'check constraint');
  UPDATE attendances SET status = 'APPROVED', approved_by = t_emp('NV02') WHERE id = att;
  PERFORM t_rejects('sửa công đã duyệt', format($q$UPDATE attendances SET edit_reason = 'x' WHERE id = %s$q$, att), 'ATTENDANCE_LOCKED');
  -- Mức lương
  PERFORM t_rejects('hai mức lương cùng lúc', format($q$INSERT INTO compensations (employee_id, valid_from, pay_type, amount) VALUES (%s, '2026-01-01', 'HOURLY', 30000)$q$, e), 'compensation_no_overlap');
  -- Phiếu lương Lê Quốc Huy trên canvas
  INSERT INTO payroll_periods (period_month) VALUES ('2026-11-01') RETURNING id INTO p;
  INSERT INTO payslips (period_id, employee_id, worked_days, base_pay, overtime_pay, allowance, short_time, insurance, advance)
  VALUES (p, t_emp('NV03'), 26, 10400000, 600000, 500000, 50000, 1092000, 2000000) RETURNING id INTO s;
  PERFORM t_eq('thực nhận', (SELECT net_pay FROM payslips WHERE id = s), 8358000::bigint);
  PERFORM t_rejects('nhập tay thực nhận', format('UPDATE payslips SET net_pay = 1 WHERE id = %s', s), 'can only be updated to DEFAULT|generated');
  PERFORM t_rejects('thực nhận âm', format('UPDATE payslips SET advance = 99000000 WHERE id = %s', s), 'check constraint');
  PERFORM t_rejects('quản lý tự chốt', format($q$UPDATE payroll_periods SET status = 'FINALIZED', finalized_by = t_emp('NV02') WHERE id = %s$q$, p), 'PERMISSION_DENIED');
  PERFORM t_rejects('trả khi chưa chốt', format($q$UPDATE payroll_periods SET status = 'PAID', finalized_by = t_emp('NV01'), paid_at = now() WHERE id = %s$q$, p), 'PAYROLL_LOCKED');
  UPDATE payroll_periods SET status = 'FINALIZED', finalized_by = t_emp('NV01') WHERE id = p;
  PERFORM t_rejects('sửa phiếu đã chốt', format('UPDATE payslips SET bonus = 1 WHERE id = %s', s), 'PAYROLL_LOCKED');
  PERFORM t_rejects('thêm phiếu vào kỳ đã chốt', format('INSERT INTO payslips (period_id, employee_id, base_pay) VALUES (%s, %s, 1)', p, e), 'PAYROLL_LOCKED');
  PERFORM t_rejects('mở lại kỳ lương', format($q$UPDATE payroll_periods SET status = 'DRAFT' WHERE id = %s$q$, p), 'PAYROLL_LOCKED');
  UPDATE payroll_periods SET status = 'PAID', paid_at = now() WHERE id = p;
END $$;
ROLLBACK;
