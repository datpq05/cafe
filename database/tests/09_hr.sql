\o /dev/null
BEGIN;
DO $$
DECLARE
  a bigint;
  s bigint;
  e bigint := t_emp('NV06');
  e2 bigint := t_emp('NV08');
  mgr bigint := t_emp('NV02');
BEGIN
  PERFORM set_config('app.employee_id', mgr::text, true);

  -- Cài đặt mới của V12
  PERFORM t_eq('attendance.early_minutes', setting_int('attendance.early_minutes'), 60::bigint);
  PERFORM t_eq('attendance.allowed_ips', (SELECT value FROM settings WHERE key = 'attendance.allowed_ips'), '[]'::jsonb);

  -- Nghỉ phép đã duyệt chặn xếp ca cùng ngày
  INSERT INTO leave_requests (employee_id, from_date, to_date, kind, status, decided_by)
  VALUES (e, '2026-12-20', '2026-12-21', 'PAID', 'APPROVED', mgr);
  PERFORM t_rejects('xếp ca ngày nghỉ phép', format($q$SELECT assign_shift(%s, '2026-12-20', 'S')$q$, e), 'ON_LEAVE');

  -- Ca bình thường
  a := assign_shift(e, '2026-12-22', 'S');
  -- Nhân viên thứ hai cũng nghỉ phép ngày 2026-12-22 thì không đổi ca sang người đó được
  INSERT INTO leave_requests (employee_id, from_date, to_date, kind, status, decided_by)
  VALUES (e2, '2026-12-22', '2026-12-22', 'UNPAID', 'APPROVED', mgr);
  INSERT INTO shift_swap_requests (assignment_id, requested_by, swap_with)
  VALUES (a, e, e2) RETURNING id INTO s;
  UPDATE shift_swap_requests SET status = 'ACCEPTED' WHERE id = s;
  PERFORM t_rejects('đổi ca cho người đang nghỉ phép', format($q$UPDATE shift_swap_requests SET status = 'APPROVED', decided_by = %s WHERE id = %s$q$, mgr, s), 'ON_LEAVE');
  UPDATE shift_swap_requests SET status = 'REJECTED', decided_by = mgr WHERE id = s;

  -- Chấm công gắn với ca sẽ khóa đổi người / giờ / hủy ca
  INSERT INTO attendances (employee_id, assignment_id, work_date, check_in, method, outside_shift, missing_minutes, ip)
  VALUES (e, a, '2026-12-22', '2026-12-22 06:32+07', 'PHONE', false, 0, '192.168.1.10'::inet);

  PERFORM t_rejects('đổi nhân viên sau chấm công', format($q$UPDATE shift_assignments SET employee_id = %s WHERE id = %s$q$, e2, a), 'SHIFT_ATTENDED');
  PERFORM t_rejects('đổi giờ sau chấm công', format($q$UPDATE shift_assignments SET starts_at = starts_at + interval '1 hour' WHERE id = %s$q$, a), 'SHIFT_ATTENDED');
  PERFORM t_rejects('hủy ca sau chấm công', format($q$UPDATE shift_assignments SET status = 'CANCELLED' WHERE id = %s$q$, a), 'SHIFT_ATTENDED');
END $$;
ROLLBACK;
