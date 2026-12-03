-- Hàm hỗ trợ kiểm thử. Chỉ tạo trong database cafe_test.
-- Nhân viên bổ sung chỉ phục vụ các kịch bản nhiều người, không có tài khoản đăng nhập.
INSERT INTO employees (code, full_name, phone, position, employment_type, has_insurance, hired_on) VALUES
  ('NV04', 'Thu ngân kiểm thử', '0000000004', 'Thu ngân', 'FULL_TIME', true, '2025-03-15'),
  ('NV05', 'Pha chế kiểm thử', '0000000005', 'Pha chế', 'PART_TIME', false, '2025-06-01'),
  ('NV07', 'Phục vụ kiểm thử', '0000000007', 'Phục vụ', 'PART_TIME', false, '2025-07-01'),
  ('NV08', 'Pha chế kiểm thử 2', '0000000008', 'Pha chế', 'PART_TIME', false, '2025-07-01'),
  ('NV10', 'Phục vụ kiểm thử 2', '0000000010', 'Phục vụ', 'PART_TIME', false, '2026-01-01');
INSERT INTO employee_roles (employee_id, role_id)
SELECT e.id, r.id FROM employees e JOIN roles r ON r.code = CASE
  WHEN e.position = 'Thu ngân' THEN 'CASHIER'
  WHEN e.position = 'Pha chế' THEN 'BARISTA' ELSE 'SERVER' END
WHERE e.code IN ('NV04', 'NV05', 'NV07', 'NV08', 'NV10');

CREATE OR REPLACE FUNCTION t_ok(label text, cond boolean) RETURNS void LANGUAGE plpgsql AS $$
BEGIN IF cond IS NOT TRUE THEN RAISE EXCEPTION 'KHÔNG ĐẠT: %', label; END IF; END $$;

CREATE OR REPLACE FUNCTION t_eq(label text, got anyelement, want anyelement) RETURNS void LANGUAGE plpgsql AS $$
BEGIN IF got IS DISTINCT FROM want THEN RAISE EXCEPTION 'KHÔNG ĐẠT: %: được %, mong đợi %', label, got, want; END IF; END $$;

-- Câu lệnh phải bị từ chối với đúng mã lỗi; chạy được hoặc lỗi khác đều là không đạt.
CREATE OR REPLACE FUNCTION t_rejects(label text, stmt text, pattern text) RETURNS void LANGUAGE plpgsql AS $$
DECLARE passed boolean := false;
BEGIN
  BEGIN
    EXECUTE stmt;
    passed := true;
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM !~ pattern THEN RAISE EXCEPTION 'KHÔNG ĐẠT: %: lỗi khác mong đợi: %', label, SQLERRM; END IF;
  END;
  IF passed THEN RAISE EXCEPTION 'KHÔNG ĐẠT: %: lệnh đáng lẽ bị từ chối', label; END IF;
END $$;

CREATE OR REPLACE FUNCTION t_emp(c text) RETURNS bigint LANGUAGE sql STABLE AS $$ SELECT id FROM employees WHERE code = c $$;
CREATE OR REPLACE FUNCTION t_var(s text, v text) RETURNS bigint LANGUAGE sql STABLE AS $$
  SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE p.sku = s AND pv.name = v $$;
CREATE OR REPLACE FUNCTION t_shift() RETURNS bigint LANGUAGE sql STABLE AS $$ SELECT id FROM cash_shifts WHERE status = 'OPEN' LIMIT 1 $$;
CREATE OR REPLACE FUNCTION t_order(ch text, cust bigint DEFAULT NULL) RETURNS bigint LANGUAGE sql AS $$
  INSERT INTO orders (channel, table_id, customer_id) VALUES (ch, CASE WHEN ch = 'DINE_IN' THEN (SELECT id FROM cafe_tables WHERE code = '05') END, cust) RETURNING id $$;
CREATE OR REPLACE FUNCTION t_item(o bigint, s text, v text, q int DEFAULT 1) RETURNS bigint LANGUAGE sql AS $$
  INSERT INTO order_items (order_id, variant_id, quantity) VALUES (o, t_var(s, v), q) RETURNING id $$;
CREATE OR REPLACE FUNCTION t_pay(o bigint) RETURNS bigint LANGUAGE sql AS $$
  INSERT INTO payments (order_id, method, amount, tendered, status, cash_shift_id) SELECT id, 'CASH', total, total, 'PAID', t_shift() FROM orders WHERE id = o RETURNING id $$;
CREATE OR REPLACE FUNCTION t_finish(o bigint) RETURNS void LANGUAGE plpgsql AS $$
DECLARE s text;
BEGIN FOREACH s IN ARRAY ARRAY['CONFIRMED', 'PREPARING', 'READY', 'COMPLETED'] LOOP UPDATE orders SET status = s WHERE id = o; END LOOP; END $$;
