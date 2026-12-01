\o /dev/null
BEGIN;
DO $$
DECLARE o bigint; i bigint; c bigint; tok uuid; k uuid := gen_random_uuid(); a uuid := gen_random_uuid(); n bigint; oldname text;
BEGIN
  SELECT min(id) INTO c FROM customers;
  PERFORM set_config('app.customer_id', c::text, true);
  PERFORM set_config('app.employee_id', t_emp('NV09')::text, true);
  o := t_order('TAKEAWAY');
  SELECT guest_token INTO tok FROM orders WHERE id = o;
  PERFORM t_ok('token được sinh', tok IS NOT NULL);
  PERFORM t_rejects('token duy nhất', format($q$INSERT INTO orders (channel, guest_token) VALUES ('TAKEAWAY', %L)$q$, tok), 'duplicate key');
  PERFORM t_ok('audit khách và không lộ token', EXISTS (SELECT 1 FROM audit_log WHERE module = 'orders' AND record_id = o::text
    AND customer_id = c AND NOT (new_value ? 'guest_token')));
  PERFORM t_ok('lịch sử khách', EXISTS (SELECT 1 FROM order_status_history WHERE order_id = o AND changed_by_customer = c));
  SELECT count(*) INTO n FROM audit_log WHERE module = 'employees' AND record_id = t_emp('NV09')::text;
  UPDATE employees SET failed_logins = 3, failed_pins = 2, login_locked_until = now(), pin_locked_until = now(),
    last_failed_login_at = now() WHERE id = t_emp('NV09');
  PERFORM t_eq('không audit trạng thái khóa', (SELECT count(*) FROM audit_log WHERE module = 'employees' AND record_id = t_emp('NV09')::text), n);
  SELECT full_name INTO oldname FROM employees WHERE id = t_emp('NV09');
  UPDATE employees SET full_name = oldname || ' test', failed_logins = 4,
    last_failed_login_at = now() + interval '1 second' WHERE id = t_emp('NV09');
  PERFORM t_ok('audit không chứa thông tin khóa', EXISTS (SELECT 1 FROM audit_log WHERE module = 'employees' AND record_id = t_emp('NV09')::text
    AND action = 'UPDATE' AND old_value ->> 'full_name' = oldname AND new_value ->> 'full_name' = oldname || ' test'
    AND NOT (old_value ?| ARRAY['guest_token','failed_logins','failed_pins','login_locked_until','pin_locked_until','last_failed_login_at'])
    AND NOT (new_value ?| ARRAY['guest_token','failed_logins','failed_pins','login_locked_until','pin_locked_until','last_failed_login_at'])));
  i := t_item(o, 'CF03', 'M');
  PERFORM t_rejects('không ghi sẵn người duyệt', format($q$UPDATE order_items SET cancel_approved_by = t_emp('NV02') WHERE id = %s$q$, i), 'ITEM_LOCKED');
  PERFORM t_rejects('không ghi sẵn lý do', format($q$UPDATE order_items SET cancel_reason = 'x' WHERE id = %s$q$, i), 'ITEM_LOCKED');
  PERFORM t_rejects('không tạo món có thông tin hủy', format($q$INSERT INTO order_items (order_id, variant_id, quantity, cancel_approved_by) VALUES (%s, t_var('CF03', 'M'), 1, t_emp('NV02'))$q$, o), 'ITEM_LOCKED');
  PERFORM t_rejects('hủy món thiếu lý do', format($q$UPDATE order_items SET kitchen_status = 'CANCELLED' WHERE id = %s$q$, i), 'order_item_cancel_reason');
  UPDATE orders SET status = 'CONFIRMED' WHERE id = o;
  PERFORM t_ok('lịch sử đổi trạng thái ghi khách', EXISTS (SELECT 1 FROM order_status_history
    WHERE order_id = o AND new_status = 'CONFIRMED' AND changed_by_customer = c));
  UPDATE orders SET guest_token = gen_random_uuid(), note = 'đổi token' WHERE id = o;
  PERFORM t_ok('audit cập nhật không lộ token', NOT EXISTS (SELECT 1 FROM audit_log
    WHERE module = 'orders' AND record_id = o::text AND (old_value ? 'guest_token' OR new_value ? 'guest_token')));
  UPDATE orders SET status = 'PREPARING' WHERE id = o;
  PERFORM t_rejects('thiếu duyệt', format($q$UPDATE order_items SET kitchen_status = 'CANCELLED', cancel_reason = 'x' WHERE id = %s$q$, i), 'PERMISSION_DENIED');
  PERFORM t_rejects('người duyệt không có quyền', format($q$UPDATE order_items SET kitchen_status = 'CANCELLED', cancel_reason = 'x', cancel_approved_by = t_emp('NV09') WHERE id = %s$q$, i), 'PERMISSION_DENIED');
  UPDATE order_items SET kitchen_status = 'CANCELLED', cancel_reason = 'Khách đổi ý', cancel_approved_by = t_emp('NV02') WHERE id = i;
  PERFORM t_rejects('không sửa lý do sau hủy', format($q$UPDATE order_items SET cancel_reason = 'khác' WHERE id = %s$q$, i), 'ITEM_LOCKED');
  PERFORM t_rejects('không xóa người duyệt sau hủy', format($q$UPDATE order_items SET cancel_approved_by = NULL WHERE id = %s$q$, i), 'ITEM_LOCKED');
  PERFORM t_ok('audit hủy món ghi người duyệt', EXISTS (SELECT 1 FROM audit_log WHERE module = 'order_items' AND record_id = i::text
    AND employee_id = t_emp('NV09') AND new_value ->> 'cancel_approved_by' = t_emp('NV02')::text));
  INSERT INTO approval_tokens (id, approver_id, requester_id, permission_code, target, expires_at)
    VALUES (a, t_emp('NV02'), t_emp('NV09'), 'ORDER_CANCEL', 'item:1', now() + interval '2 minutes');
  UPDATE approval_tokens SET used_at = now() WHERE id = a;
  PERFORM t_ok('ghi token duyệt', (SELECT used_at IS NOT NULL FROM approval_tokens WHERE id = a));
  INSERT INTO request_keys (key, actor, endpoint, body_hash) VALUES (k, 'staff:1', '/orders', 'hash');
  PERFORM t_rejects('khóa yêu cầu duy nhất', format($q$INSERT INTO request_keys (key, actor, endpoint, body_hash) VALUES (%L, 'staff:1', '/orders', 'hash')$q$, k), 'duplicate key');
  INSERT INTO request_keys (key, actor, endpoint, body_hash) VALUES (k, 'staff:2', '/orders', 'hash'), (k, 'staff:1', '/payments', 'hash');
  PERFORM t_ok('cài đặt mới', (SELECT count(*) = 3 FROM settings WHERE (key, value) IN
    (('order.takeaway_prepaid', 'true'::jsonb), ('order.web_expire_minutes', '30'::jsonb), ('payment.vnpay_expire_minutes', '15'::jsonb))));
  PERFORM t_ok('quyền bảng mới', has_table_privilege('cafe_app', 'approval_tokens', 'SELECT')
    AND has_table_privilege('cafe_app', 'approval_tokens', 'INSERT') AND has_table_privilege('cafe_app', 'approval_tokens', 'UPDATE')
    AND has_table_privilege('cafe_app', 'request_keys', 'SELECT')
    AND has_table_privilege('cafe_app', 'request_keys', 'INSERT') AND has_table_privilege('cafe_app', 'request_keys', 'UPDATE')
    AND NOT has_table_privilege('cafe_app', 'approval_tokens', 'DELETE') AND NOT has_table_privilege('cafe_app', 'request_keys', 'DELETE'));
END $$;
SET LOCAL ROLE cafe_app;
DO $$
DECLARE o bigint; c bigint; k text := encode(sha256(convert_to('khong-ton-tai', 'UTF8')), 'hex');
BEGIN
  SELECT min(id) INTO c FROM customers;
  PERFORM set_config('app.employee_id', '', true);
  PERFORM set_config('app.customer_id', c::text, true);
  o := t_order('TAKEAWAY', c);
  PERFORM t_ok('audit khách không có nhân viên', EXISTS (SELECT 1 FROM audit_log
    WHERE module = 'orders' AND record_id = o::text AND action = 'INSERT'
      AND customer_id = c AND employee_id IS NULL));
  PERFORM t_ok('lịch sử khách không có nhân viên', EXISTS (SELECT 1 FROM order_status_history
    WHERE order_id = o AND changed_by_customer = c AND changed_by IS NULL));
  INSERT INTO unknown_login_attempts (username_key, last_failed_login_at) VALUES (k, clock_timestamp());
  PERFORM t_eq('bộ đếm tên không tồn tại mặc định bằng 0',
    (SELECT failed_logins FROM unknown_login_attempts WHERE username_key = k), 0);
  UPDATE unknown_login_attempts SET failed_logins = 5,
    login_locked_until = clock_timestamp() + interval '5 minutes' WHERE username_key = k;
  PERFORM t_ok('cafe_app cập nhật trạng thái khóa tên không tồn tại',
    (SELECT failed_logins = 5 AND login_locked_until > clock_timestamp() FROM unknown_login_attempts WHERE username_key = k));
  PERFORM t_rejects('không lưu tên đăng nhập gốc',
    $q$INSERT INTO unknown_login_attempts (username_key, last_failed_login_at) VALUES ('khong-ton-tai', clock_timestamp())$q$,
    'unknown_login_attempts_username_key_check');
  DELETE FROM unknown_login_attempts WHERE username_key = k;
  PERFORM t_ok('cafe_app có thể dọn bộ đếm tên không tồn tại',
    NOT EXISTS (SELECT 1 FROM unknown_login_attempts WHERE username_key = k));
END $$;
ROLLBACK;
