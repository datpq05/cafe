-- Nền tảng đơn hàng: danh tính khách, duyệt hủy và khóa yêu cầu.
ALTER TABLE employees
  ADD COLUMN failed_logins int NOT NULL DEFAULT 0 CHECK (failed_logins >= 0),
  ADD COLUMN login_locked_until timestamptz,
  ADD COLUMN last_failed_login_at timestamptz,
  ADD COLUMN failed_pins int NOT NULL DEFAULT 0 CHECK (failed_pins >= 0),
  ADD COLUMN pin_locked_until timestamptz;

CREATE TABLE unknown_login_attempts (
  username_key text PRIMARY KEY CHECK (username_key ~ '^[0-9a-f]{64}$'),
  failed_logins int NOT NULL DEFAULT 0 CHECK (failed_logins >= 0),
  login_locked_until timestamptz,
  last_failed_login_at timestamptz NOT NULL
);
CREATE INDEX unknown_login_attempts_last_failed_idx ON unknown_login_attempts (last_failed_login_at);
GRANT SELECT, INSERT, UPDATE, DELETE ON unknown_login_attempts TO cafe_app;

-- Cùng quy tắc khóa cho tài khoản thật và tên đăng nhập không nhận diện được.
CREATE FUNCTION next_login_attempt(prior_count int, prior_lock timestamptz, prior_failure timestamptz,
                                   attempted_at timestamptz, password_matches boolean)
RETURNS TABLE (failed_logins int, login_locked_until timestamptz, last_failed_login_at timestamptz, already_locked boolean)
LANGUAGE sql STABLE AS $$
  WITH state AS (
    SELECT coalesce(prior_lock > attempted_at, false) AS locked,
           CASE WHEN prior_lock IS NOT NULL OR prior_failure IS NULL OR prior_failure < attempted_at - interval '24 hours'
                THEN 1 ELSE least(prior_count, 4) + 1 END AS next_count
  )
  SELECT CASE WHEN locked THEN prior_count WHEN password_matches THEN 0 ELSE next_count END,
         CASE WHEN locked THEN prior_lock
              WHEN NOT password_matches AND next_count = 5 THEN attempted_at + interval '5 minutes' END,
         CASE WHEN locked THEN prior_failure WHEN NOT password_matches THEN attempted_at END,
         locked
  FROM state
$$;

CREATE FUNCTION current_customer_id() RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT nullif(current_setting('app.customer_id', true), '')::bigint $$;

ALTER TABLE audit_log ADD COLUMN customer_id bigint REFERENCES customers;
ALTER TABLE order_status_history ADD COLUMN changed_by_customer bigint REFERENCES customers;
ALTER TABLE orders ADD COLUMN guest_token uuid NOT NULL DEFAULT gen_random_uuid() UNIQUE;
ALTER TABLE order_items
  ADD COLUMN cancel_reason text,
  ADD COLUMN cancel_approved_by bigint REFERENCES employees;
ALTER TABLE order_items ADD CONSTRAINT order_item_cancel_reason
  CHECK (kitchen_status <> 'CANCELLED' OR btrim(coalesce(cancel_reason, '')) <> '');

CREATE OR REPLACE FUNCTION audit_row() RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, pg_temp AS $$
DECLARE o jsonb; n jsonb; oldv jsonb; newv jsonb;
  secret text[] := ARRAY['password_hash', 'pin_hash', 'updated_at', 'failed_logins', 'login_locked_until', 'last_failed_login_at',
                         'failed_pins', 'pin_locked_until', 'guest_token'];
BEGIN
  IF TG_OP <> 'INSERT' THEN o := to_jsonb(OLD) - secret; END IF;
  IF TG_OP <> 'DELETE' THEN n := to_jsonb(NEW) - secret; END IF;
  IF TG_OP = 'UPDATE' THEN
    SELECT jsonb_object_agg(key, o -> key), jsonb_object_agg(key, n -> key) INTO oldv, newv
    FROM jsonb_object_keys(n) key WHERE o -> key IS DISTINCT FROM n -> key;
    IF newv IS NULL THEN RETURN NULL; END IF;
  ELSE oldv := o; newv := n; END IF;
  INSERT INTO audit_log (employee_id, customer_id, action, module, record_id, old_value, new_value, ip, device)
  VALUES (current_employee_id(), current_customer_id(), TG_OP, TG_TABLE_NAME,
          coalesce(n ->> 'id', o ->> 'id', n ->> 'key', o ->> 'key'), oldv, newv,
          nullif(current_setting('app.ip', true), '')::inet, nullif(current_setting('app.device', true), ''));
  RETURN NULL;
END $$;

-- Hủy món cũng phải lưu người thực hiện, người duyệt và giá trị trước/sau.
CREATE TRIGGER t_audit AFTER INSERT OR UPDATE OR DELETE ON order_items FOR EACH ROW EXECUTE FUNCTION audit_row();

CREATE OR REPLACE FUNCTION orders_after() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE earned bigint; used bigint; bal bigint;
BEGIN
  IF TG_OP = 'INSERT' OR NEW.status <> OLD.status THEN
    INSERT INTO order_status_history (order_id, old_status, new_status, changed_by, changed_by_customer)
    VALUES (NEW.id, CASE WHEN TG_OP = 'UPDATE' THEN OLD.status END, NEW.status, current_employee_id(), current_customer_id());
  END IF;
  IF TG_OP = 'INSERT' THEN RETURN NULL; END IF;
  IF NEW.table_id IS DISTINCT FROM OLD.table_id THEN
    INSERT INTO order_table_moves (order_id, from_table_id, to_table_id, moved_by) VALUES (NEW.id, OLD.table_id, NEW.table_id, current_employee_id());
  END IF;
  IF NEW.customer_id IS DISTINCT FROM OLD.customer_id THEN PERFORM recalc_order(NEW.id); END IF;
  IF NEW.status <> OLD.status THEN
    IF NEW.status = 'CONFIRMED' THEN
      PERFORM refresh_payment_status(NEW.id);
    ELSIF NEW.status = 'PREPARING' THEN
      UPDATE order_items SET kitchen_status = 'PREPARING' WHERE order_id = NEW.id AND kitchen_status = 'QUEUED';
    ELSIF NEW.status = 'READY' THEN
      UPDATE order_items SET kitchen_status = 'READY' WHERE order_id = NEW.id AND kitchen_status IN ('QUEUED', 'PREPARING');
    ELSIF NEW.status = 'COMPLETED' THEN
      UPDATE order_items SET kitchen_status = 'SERVED' WHERE order_id = NEW.id AND kitchen_status <> 'CANCELLED';
      UPDATE cafe_tables SET is_dirty = true WHERE id = NEW.table_id
        AND NOT EXISTS (SELECT 1 FROM orders WHERE table_id = NEW.table_id AND status NOT IN ('COMPLETED', 'CANCELLED'));
    ELSIF NEW.status = 'CANCELLED' THEN
      UPDATE promotions p SET used_count = used_count - 1 FROM order_discounts d WHERE d.order_id = NEW.id AND d.promotion_id = p.id;
      UPDATE reward_redemptions SET used_order_id = NULL, used_at = NULL WHERE used_order_id = NEW.id;
      SELECT -coalesce(sum(points), 0) INTO used FROM points_ledger WHERE order_id = NEW.id AND kind = 'REDEEM_ORDER';
      IF used > 0 THEN
        INSERT INTO points_ledger (customer_id, order_id, kind, points, reason) VALUES (NEW.customer_id, NEW.id, 'REVERSE', used, 'Hủy đơn ' || NEW.code);
      END IF;
    END IF;
  END IF;
  IF (NEW.status, NEW.payment_status) IS DISTINCT FROM (OLD.status, OLD.payment_status) THEN
    PERFORM award_points(NEW.id);
    IF NEW.payment_status = 'REFUNDED' AND OLD.payment_status = 'PAID' AND NEW.status = 'COMPLETED' AND NEW.customer_id IS NOT NULL THEN
      SELECT points INTO earned FROM points_ledger WHERE order_id = NEW.id AND kind = 'EARN';
      SELECT points_balance INTO bal FROM customers WHERE id = NEW.customer_id FOR UPDATE;
      UPDATE customers SET total_spent = greatest(0, total_spent - NEW.total) WHERE id = NEW.customer_id;
      IF least(earned, bal) > 0 THEN
        INSERT INTO points_ledger (customer_id, order_id, kind, points, reason)
        VALUES (NEW.customer_id, NEW.id, 'REVERSE', -least(earned, bal), 'Hoàn tiền đơn ' || NEW.code);
      END IF;
    END IF;
  END IF;
  RETURN NULL;
END $$;

CREATE OR REPLACE FUNCTION order_items_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE o orders; p products; v product_variants; t time := (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::time;
BEGIN
  IF TG_OP = 'DELETE' THEN
    PERFORM require_editable_order(OLD.order_id);
    IF OLD.deducted_at IS NOT NULL THEN PERFORM fail('ITEM_STARTED', 'món đã pha, hãy hủy món'); END IF;
    RETURN OLD;
  END IF;
  IF TG_OP = 'INSERT' THEN
    IF NEW.cancel_reason IS NOT NULL OR NEW.cancel_approved_by IS NOT NULL THEN
      PERFORM fail('ITEM_LOCKED', 'chỉ ghi thông tin hủy khi hủy món');
    END IF;
    o := require_editable_order(NEW.order_id);
    SELECT * INTO v FROM product_variants WHERE id = NEW.variant_id;
    SELECT * INTO p FROM products WHERE id = v.product_id FOR SHARE;
    IF p.status <> 'ACTIVE' OR NOT v.is_active OR NOT (SELECT is_active FROM categories WHERE id = p.category_id) THEN
      PERFORM fail('PRODUCT_UNAVAILABLE', p.name || ' không còn bán');
    END IF;
    IF (o.channel = 'DINE_IN' AND NOT p.sell_dine_in) OR (o.channel = 'TAKEAWAY' AND NOT p.sell_takeaway)
       OR (p.available_from IS NOT NULL AND t < p.available_from) OR (p.available_to IS NOT NULL AND t > p.available_to) THEN
      PERFORM fail('PRODUCT_UNAVAILABLE', p.name || ' không bán ở kênh hoặc giờ này');
    END IF;
    NEW.product_name := p.name; NEW.variant_name := v.name; NEW.station := p.station; NEW.base_price := v.price;
    NEW.options_price := 0; NEW.kitchen_status := 'QUEUED'; NEW.deducted_at := NULL; NEW.cost_amount := NULL;
    RETURN NEW;
  END IF;
  IF (NEW.cancel_reason, NEW.cancel_approved_by) IS DISTINCT FROM (OLD.cancel_reason, OLD.cancel_approved_by)
     AND NOT (OLD.kitchen_status <> 'CANCELLED' AND NEW.kitchen_status = 'CANCELLED') THEN
    PERFORM fail('ITEM_LOCKED', 'chỉ ghi thông tin hủy khi hủy món');
  END IF;
  IF NEW.kitchen_status <> 'CANCELLED' AND (NEW.cancel_reason IS NOT NULL OR NEW.cancel_approved_by IS NOT NULL) THEN
    PERFORM fail('ITEM_LOCKED', 'món chưa hủy không có thông tin hủy');
  END IF;
  IF (NEW.variant_id, NEW.product_name, NEW.variant_name, NEW.station, NEW.base_price) IS DISTINCT FROM (OLD.variant_id, OLD.product_name, OLD.variant_name, OLD.station, OLD.base_price) THEN
    PERFORM fail('ITEM_LOCKED', 'không sửa món và giá đã ghi');
  END IF;
  IF pg_trigger_depth() = 1 AND (NEW.options_price, NEW.deducted_at, NEW.cost_amount) IS DISTINCT FROM (OLD.options_price, OLD.deducted_at, OLD.cost_amount) THEN
    PERFORM fail('ITEM_LOCKED', 'giá tùy chọn và giá vốn do hệ thống tính');
  END IF;
  IF NEW.order_id <> OLD.order_id THEN
    PERFORM require_editable_order(least(OLD.order_id, NEW.order_id));
    PERFORM require_editable_order(greatest(OLD.order_id, NEW.order_id));
    IF (SELECT count(DISTINCT channel) FROM orders WHERE id IN (OLD.order_id, NEW.order_id)) > 1 THEN
      PERFORM fail('ITEM_LOCKED', 'không chuyển món giữa tại chỗ và mang đi');
    END IF;
  END IF;
  IF NEW.quantity <> OLD.quantity THEN
    PERFORM require_editable_order(NEW.order_id);
    IF OLD.deducted_at IS NOT NULL THEN PERFORM fail('ITEM_STARTED', 'món đã pha, không đổi số lượng'); END IF;
  END IF;
  IF NEW.options_price <> OLD.options_price AND OLD.deducted_at IS NOT NULL THEN PERFORM fail('ITEM_STARTED', 'món đã pha'); END IF;
  IF NEW.kitchen_status <> OLD.kitchen_status THEN
    SELECT * INTO o FROM orders WHERE id = NEW.order_id;
    IF NEW.kitchen_status = 'CANCELLED' THEN
      PERFORM require_editable_order(NEW.order_id);
      IF OLD.deducted_at IS NOT NULL THEN PERFORM require_permission(NEW.cancel_approved_by, 'ORDER_CANCEL'); END IF;
      IF OLD.kitchen_status = 'SERVED' THEN PERFORM fail('ITEM_INVALID_TRANSITION', 'món đã giao'); END IF;
    ELSE
      IF array_position(ARRAY['QUEUED', 'PREPARING', 'READY', 'SERVED'], NEW.kitchen_status)
         < coalesce(array_position(ARRAY['QUEUED', 'PREPARING', 'READY', 'SERVED'], OLD.kitchen_status), 9) THEN
        PERFORM fail('ITEM_INVALID_TRANSITION', OLD.kitchen_status || ' -> ' || NEW.kitchen_status);
      END IF;
      IF o.status IN ('PENDING', 'CANCELLED') THEN PERFORM fail('ITEM_INVALID_TRANSITION', 'đơn chưa xác nhận hoặc đã hủy'); END IF;
      IF OLD.deducted_at IS NULL THEN
        NEW.deducted_at := now();
        NEW.cost_amount := deduct_order_item(NEW.id);
      END IF;
    END IF;
  END IF;
  RETURN NEW;
END $$;

CREATE TABLE approval_tokens (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  approver_id bigint NOT NULL REFERENCES employees,
  requester_id bigint NOT NULL REFERENCES employees,
  permission_code text NOT NULL REFERENCES permissions(code),
  target text NOT NULL,
  expires_at timestamptz NOT NULL,
  used_at timestamptz
);
CREATE TABLE request_keys (
  key uuid NOT NULL,
  actor text NOT NULL,
  endpoint text NOT NULL,
  body_hash text NOT NULL,
  status int,
  response jsonb,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (key, actor, endpoint)
);
GRANT SELECT, INSERT, UPDATE ON approval_tokens, request_keys TO cafe_app;

INSERT INTO settings (key, value, description) VALUES
  ('order.takeaway_prepaid', 'true', 'Đơn mang đi phải trả trước'),
  ('order.web_expire_minutes', '30', 'Thời gian hết hạn đơn web, phút'),
  ('payment.vnpay_expire_minutes', '15', 'Thời gian hết hạn VNPAY, phút');
