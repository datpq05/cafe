\o /dev/null
BEGIN;
DO $$
DECLARE p bigint;
BEGIN
  PERFORM set_config('app.employee_id', t_emp('NV02')::text, true);
  PERFORM set_config('app.ip', '10.0.0.5', true);
  UPDATE product_variants SET price = 57000 WHERE id = t_var('CF03', 'M');
  PERFORM t_ok('nhật ký đổi giá', EXISTS (SELECT 1 FROM audit_log WHERE module = 'product_variants' AND employee_id = t_emp('NV02') AND ip = '10.0.0.5'
    AND old_value = '{"price": 55000}' AND new_value = '{"price": 57000}'));
  UPDATE employees SET pin_hash = 'bi-mat', password_hash = 'bi-mat' WHERE code = 'NV09';
  INSERT INTO employees (code, full_name, position, employment_type, hired_on, pin_hash) VALUES ('NV99', 'Thử', 'Phục vụ', 'PART_TIME', '2026-01-01', 'bi-mat');
  PERFORM t_ok('nhật ký không chứa bản băm', NOT EXISTS (SELECT 1 FROM audit_log WHERE coalesce(old_value::text, '') || coalesce(new_value::text, '') LIKE '%bi-mat%'));
  PERFORM t_rejects('sửa nhật ký', $q$UPDATE audit_log SET action = 'x'$q$, 'APPEND_ONLY');
  PERFORM t_rejects('xóa nhật ký', 'DELETE FROM audit_log', 'APPEND_ONLY');
  PERFORM t_rejects('cắt nhật ký', 'TRUNCATE audit_log', 'APPEND_ONLY');
  INSERT INTO payroll_periods (period_month) VALUES ('2026-10-01') RETURNING id INTO p;
  INSERT INTO payslips (period_id, employee_id, base_pay) SELECT p, id, 1000000 FROM employees WHERE code IN ('NV03', 'NV06');
  INSERT INTO cash_transactions (fund, direction, category_id, amount, employee_id, note, created_by) SELECT 'BANK', 'OUT', id, 500000, t_emp('NV03'), 'Tạm ứng', t_emp('NV01') FROM expense_categories WHERE code = 'ADVANCE';
  UPDATE employees SET status = 'TERMINATED', terminated_on = '2026-12-01' WHERE code = 'NV99';
  INSERT INTO employee_roles SELECT t_emp('NV99'), id FROM roles WHERE code = 'OWNER';
  PERFORM t_ok('người nghỉ việc mất quyền', NOT has_permission(t_emp('NV99'), 'ORDER_REFUND'));
  PERFORM t_ok('quyền cần PIN không phải toàn quyền', NOT has_permission(t_emp('NV09'), 'ORDER_REFUND'));
END $$;

SET LOCAL ROLE cafe_app;
DO $$
DECLARE o bigint;
BEGIN
  PERFORM set_config('app.employee_id', t_emp('NV06')::text, true);
  PERFORM t_eq('chỉ thấy phiếu của mình', (SELECT count(*) FROM payslips), 1::bigint);
  PERFORM t_eq('chỉ thấy mức lương của mình', (SELECT count(*) FROM compensations), 1::bigint);
  PERFORM t_eq('không thấy tạm ứng người khác', (SELECT count(*) FROM cash_transactions WHERE employee_id IS NOT NULL), 0::bigint);
  PERFORM t_eq('không thấy lương trong nhật ký', (SELECT count(*) FROM audit_log WHERE module IN ('payslips', 'compensations')), 0::bigint);
  PERFORM t_eq('không thấy tạm ứng trong nhật ký', (SELECT count(*) FROM audit_log WHERE module = 'cash_transactions' AND new_value ->> 'employee_id' IS NOT NULL), 0::bigint);
  PERFORM t_eq('không thấy lãi lỗ', (SELECT count(*) FROM v_profit_report), 0::bigint);
  PERFORM t_rejects('đọc thẳng view lãi lỗ', 'SELECT * FROM v_profit_monthly', 'permission denied');
  PERFORM t_rejects('tự thêm phiếu lương', $q$INSERT INTO payslips (period_id, employee_id, base_pay) SELECT period_id, t_emp('NV07'), 1 FROM payslips$q$, 'row-level security');
  PERFORM t_rejects('ghi nhật ký giả', $q$INSERT INTO audit_log (action, module) VALUES ('x', 'x')$q$, 'permission denied');
  PERFORM t_rejects('xóa đơn', 'DELETE FROM orders', 'permission denied');
  PERFORM t_rejects('xóa sổ điểm', 'DELETE FROM points_ledger', 'permission denied');
  -- Ứng dụng vẫn bán hàng trọn vòng bằng vai trò hạn chế
  PERFORM set_config('app.employee_id', t_emp('NV09')::text, true);
  o := t_order('TAKEAWAY', (SELECT min(id) FROM customers)); PERFORM t_item(o, 'CF03', 'M'); PERFORM t_pay(o); PERFORM t_finish(o);
  PERFORM t_eq('bán trọn vòng', (SELECT status || '/' || payment_status FROM orders WHERE id = o), 'COMPLETED/PAID');
  PERFORM t_ok('nhật ký vẫn ghi', EXISTS (SELECT 1 FROM audit_log WHERE module = 'orders' AND record_id = o::text AND employee_id = t_emp('NV09')));
  PERFORM set_config('app.employee_id', t_emp('NV01')::text, true);
  PERFORM t_eq('chủ quán thấy hết phiếu lương', (SELECT count(*) FROM payslips), 2::bigint);
  PERFORM t_ok('chủ quán thấy lãi lỗ', (SELECT count(*) > 0 FROM v_profit_report));
  -- Chưa khai báo người dùng thì không thấy gì
  PERFORM set_config('app.employee_id', '', true);
  PERFORM t_eq('không khai báo người dùng', (SELECT count(*) FROM payslips), 0::bigint);
END $$;
ROLLBACK;

-- Dữ liệu mẫu đủ số lượng (FR-017)
DO $$ BEGIN
  PERFORM t_ok('20 món', (SELECT count(*) >= 20 FROM products)); PERFORM t_ok('8 danh mục', (SELECT count(*) >= 8 FROM categories));
  PERFORM t_ok('10 khách', (SELECT count(*) >= 10 FROM customers)); PERFORM t_ok('10 nhân viên', (SELECT count(*) >= 10 FROM employees));
  PERFORM t_ok('10 khuyến mãi', (SELECT count(*) >= 10 FROM promotions)); PERFORM t_ok('20 đơn', (SELECT count(*) >= 20 FROM orders));
END $$;
