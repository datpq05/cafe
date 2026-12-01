\o /dev/null
BEGIN;
DO $$
DECLARE
  owner_id bigint := t_emp('NV01');
  staff_id bigint := t_emp('NV06');
  acct_role_id bigint;
  acct_emp_id bigint;
  o bigint;
  s bigint;
  before_cash bigint;
  before_bank bigint;
  after_cash bigint;
  after_bank bigint;
BEGIN
  -- Nhân viên không có REPORT_VIEW bị từ chối
  SET LOCAL ROLE cafe_app;
  PERFORM set_config('app.employee_id', staff_id::text, true);
  PERFORM t_rejects('thiếu quyền xem báo cáo bị từ chối', 'SELECT * FROM fund_balances()', 'FORBIDDEN');

  -- Tạo một nhân viên chỉ có REPORT_VIEW (không có PAYROLL_VIEW) để xác minh không bị RLS ẩn dòng tạm ứng
  RESET ROLE;
  INSERT INTO roles (code, name) VALUES ('REPORT_ONLY', 'Xem báo cáo') RETURNING id INTO acct_role_id;
  INSERT INTO role_permissions (role_id, permission_code) VALUES (acct_role_id, 'REPORT_VIEW');
  INSERT INTO employees (code, full_name, position, employment_type, hired_on)
  VALUES ('NV98', 'Kế toán báo cáo', 'Kế toán', 'FULL_TIME', '2026-01-01')
  RETURNING id INTO acct_emp_id;
  INSERT INTO employee_roles (employee_id, role_id) VALUES (acct_emp_id, acct_role_id);

  SET LOCAL ROLE cafe_app;
  PERFORM set_config('app.employee_id', acct_emp_id::text, true);
  SELECT balance INTO before_cash FROM fund_balances() WHERE fund = 'CASH';
  SELECT balance INTO before_bank FROM fund_balances() WHERE fund = 'BANK';

  -- Ghi thu bán hàng tiền mặt, chuyển khoản, và chi tạm ứng (employee_id IS NOT NULL)
  RESET ROLE;
  PERFORM set_config('app.employee_id', owner_id::text, true);
  INSERT INTO cash_shifts (register, opened_by, opening_cash) VALUES ('POS-FUNDS', owner_id, 0) RETURNING id INTO s;
  o := t_order('TAKEAWAY', NULL);
  PERFORM t_item(o, 'CF03', 'M');
  INSERT INTO payments (order_id, method, amount, tendered, status, cash_shift_id, paid_at, received_by)
  VALUES (o, 'CASH', 55000, 60000, 'PAID', s, now(), owner_id);

  INSERT INTO cash_transactions (fund, direction, category_id, amount, employee_id, note, created_by)
  SELECT 'BANK', 'OUT', id, 300000, staff_id, 'Tạm ứng test', owner_id
  FROM expense_categories WHERE code = 'ADVANCE';

  SET LOCAL ROLE cafe_app;
  PERFORM set_config('app.employee_id', acct_emp_id::text, true);
  SELECT balance INTO after_cash FROM fund_balances() WHERE fund = 'CASH';
  SELECT balance INTO after_bank FROM fund_balances() WHERE fund = 'BANK';

  PERFORM t_eq('tiền mặt tăng đúng 55000', after_cash - before_cash, 55000::bigint);
  PERFORM t_eq('ngân hàng giảm đúng 300000 dù thiếu PAYROLL_VIEW', before_bank - after_bank, 300000::bigint);
END $$;
ROLLBACK;
