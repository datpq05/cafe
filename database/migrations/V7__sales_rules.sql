-- Quy tắc đơn, thanh toán, khuyến mãi và điểm.
-- Các cột tổng hợp (tổng tiền, trạng thái thanh toán, điểm) chỉ được đổi từ trigger: pg_trigger_depth() > 1.

CREATE FUNCTION next_queue_number(p_date date) RETURNS int LANGUAGE sql AS $$
  INSERT INTO daily_counters VALUES (p_date, 'TAKEAWAY', 1)
  ON CONFLICT (business_date, name) DO UPDATE SET value = daily_counters.value + 1
  RETURNING value
$$;

-- Đơn còn sửa được món hay không. Khóa dòng đơn để thao tác song song phải xếp hàng.
CREATE FUNCTION require_editable_order(p_order bigint) RETURNS orders LANGUAGE plpgsql AS $$
DECLARE o orders;
BEGIN
  SELECT * INTO o FROM orders WHERE id = p_order FOR UPDATE;
  IF o.status IN ('COMPLETED', 'CANCELLED') OR o.payment_status IN ('PAID', 'REFUNDED') THEN
    PERFORM fail('ORDER_LOCKED', o.code || ' đã thanh toán hoặc kết thúc');
  END IF;
  IF EXISTS (SELECT 1 FROM payments WHERE order_id = p_order AND status = 'PENDING') THEN
    PERFORM fail('ORDER_LOCKED', o.code || ' đang chờ thanh toán');
  END IF;
  RETURN o;
END $$;

-- Số tiền giảm của khuyến mãi cho đơn; báo lỗi khi đơn không còn đủ điều kiện về giá trị.
CREATE FUNCTION promotion_amount(p_order bigint, p_promo bigint, p_requested bigint) RETURNS bigint LANGUAGE plpgsql STABLE AS $$
DECLARE p promotions; base bigint; sub bigint; limited boolean; amt bigint;
BEGIN
  SELECT * INTO p FROM promotions WHERE id = p_promo;
  SELECT coalesce(sum(line_total), 0) INTO sub FROM order_items WHERE order_id = p_order AND kitchen_status <> 'CANCELLED';
  IF sub < p.min_order THEN PERFORM fail('PROMO_MIN_ORDER', 'đơn chưa đủ giá trị tối thiểu'); END IF;
  limited := EXISTS (SELECT 1 FROM promotion_products WHERE promotion_id = p.id)
          OR EXISTS (SELECT 1 FROM promotion_categories WHERE promotion_id = p.id);
  SELECT coalesce(sum(i.line_total), 0) INTO base
  FROM order_items i JOIN product_variants v ON v.id = i.variant_id JOIN products pr ON pr.id = v.product_id
  WHERE i.order_id = p_order AND i.kitchen_status <> 'CANCELLED' AND (NOT limited
    OR EXISTS (SELECT 1 FROM promotion_products x WHERE x.promotion_id = p.id AND x.product_id = pr.id)
    OR EXISTS (SELECT 1 FROM promotion_categories x WHERE x.promotion_id = p.id AND x.category_id = pr.category_id));
  IF base = 0 THEN PERFORM fail('PROMO_NOT_APPLICABLE', 'đơn không có món được áp dụng'); END IF;
  amt := CASE p.kind WHEN 'PERCENT' THEN base * p.value / 100 WHEN 'FIXED' THEN p.value ELSE coalesce(p_requested, 0) END;
  RETURN least(amt, base, coalesce(p.max_discount, amt));
END $$;

CREATE FUNCTION refresh_payment_status(p_order bigint) RETURNS void LANGUAGE plpgsql AS $$
DECLARE o orders; paid bigint; refunded bigint; pending boolean; failed boolean; items int; st text;
BEGIN
  SELECT * INTO o FROM orders WHERE id = p_order;
  SELECT coalesce(sum(amount) FILTER (WHERE status IN ('PAID', 'REFUNDED')), 0),
         coalesce(bool_or(status = 'PENDING'), false), coalesce(bool_or(status = 'FAILED'), false)
    INTO paid, pending, failed FROM payments WHERE order_id = p_order;
  SELECT coalesce(sum(r.amount), 0) INTO refunded FROM payment_refunds r JOIN payments p ON p.id = r.payment_id WHERE p.order_id = p_order;
  SELECT count(*) INTO items FROM order_items WHERE order_id = p_order AND kitchen_status <> 'CANCELLED';
  IF o.payment_status = 'UNPAID' AND paid > o.total THEN
    PERFORM fail('ORDER_OVERPAID', 'tổng đơn nhỏ hơn số đã thu');
  END IF;
  st := CASE WHEN paid > 0 AND refunded = paid THEN 'REFUNDED'
             WHEN items > 0 AND paid >= o.total AND (o.total > 0 OR o.status <> 'PENDING') THEN 'PAID' -- đơn 0 đồng tính từ lúc xác nhận
             WHEN pending THEN 'PENDING'
             WHEN failed AND paid = 0 THEN 'FAILED'
             ELSE 'UNPAID' END;
  IF st <> o.payment_status THEN UPDATE orders SET payment_status = st WHERE id = p_order; END IF;
END $$;

CREATE FUNCTION recalc_order(p_order bigint) RETURNS void LANGUAGE plpgsql AS $$
DECLARE sub bigint; disc bigint; pct int;
BEGIN
  SELECT coalesce(sum(line_total), 0) INTO sub FROM order_items WHERE order_id = p_order AND kitchen_status <> 'CANCELLED';
  SELECT (customer_tier(c.total_spent)).discount_percent INTO pct FROM orders o JOIN customers c ON c.id = o.customer_id WHERE o.id = p_order;
  UPDATE order_discounts SET amount = sub * coalesce(pct, 0) / 100 WHERE order_id = p_order AND kind = 'TIER';
  UPDATE order_discounts d SET amount = promotion_amount(p_order, d.promotion_id, d.amount) WHERE order_id = p_order AND kind = 'PROMOTION';
  SELECT coalesce(sum(amount), 0) INTO disc FROM order_discounts WHERE order_id = p_order;
  UPDATE orders SET subtotal = sub, discount_amount = disc WHERE id = p_order AND (subtotal, discount_amount) IS DISTINCT FROM (sub, disc);
  PERFORM refresh_payment_status(p_order);
END $$;

-- ĐƠN -----------------------------------------------------------------------------------------
CREATE FUNCTION orders_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN PERFORM fail('ORDER_LOCKED', 'không xóa đơn, hãy hủy'); END IF;
  IF TG_OP = 'INSERT' THEN
    IF NEW.status <> 'PENDING' OR NEW.payment_status <> 'UNPAID' OR NEW.subtotal <> 0 OR NEW.discount_amount <> 0
       OR NEW.points_used <> 0 OR NEW.points_discount <> 0 THEN
      PERFORM fail('ORDER_INVALID', 'đơn mới phải ở trạng thái ban đầu');
    END IF;
    IF NEW.channel = 'TAKEAWAY' THEN NEW.queue_number := next_queue_number(NEW.business_date); ELSE NEW.queue_number := NULL; END IF;
    NEW.created_by := coalesce(NEW.created_by, current_employee_id());
    RETURN NEW;
  END IF;
  NEW.updated_at := now();
  IF pg_trigger_depth() = 1 AND (NEW.payment_status, NEW.subtotal, NEW.discount_amount, NEW.points_used, NEW.points_discount)
     IS DISTINCT FROM (OLD.payment_status, OLD.subtotal, OLD.discount_amount, OLD.points_used, OLD.points_discount) THEN
    PERFORM fail('ORDER_DERIVED', 'tổng tiền và trạng thái thanh toán do hệ thống tính');
  END IF;
  IF (NEW.code, NEW.business_date, NEW.channel, NEW.queue_number, NEW.created_at, NEW.created_by)
     IS DISTINCT FROM (OLD.code, OLD.business_date, OLD.channel, OLD.queue_number, OLD.created_at, OLD.created_by) THEN
    PERFORM fail('ORDER_LOCKED', 'không sửa thông tin gốc của đơn');
  END IF;
  IF (OLD.status IN ('COMPLETED', 'CANCELLED') OR OLD.payment_status IN ('PAID', 'REFUNDED', 'PENDING'))
     AND (NEW.customer_id, NEW.subtotal, NEW.discount_amount, NEW.tax_rate_percent) IS DISTINCT FROM (OLD.customer_id, OLD.subtotal, OLD.discount_amount, OLD.tax_rate_percent) THEN
    PERFORM fail('ORDER_LOCKED', OLD.code || ' đã thanh toán hoặc kết thúc');
  END IF;
  IF NEW.customer_id IS DISTINCT FROM OLD.customer_id AND EXISTS (SELECT 1 FROM points_ledger WHERE order_id = OLD.id) THEN
    PERFORM fail('ORDER_LOCKED', 'đơn đã dùng điểm, không đổi khách');
  END IF;
  IF OLD.status IN ('COMPLETED', 'CANCELLED') AND NEW.table_id IS DISTINCT FROM OLD.table_id THEN
    PERFORM fail('ORDER_LOCKED', 'đơn đã kết thúc');
  END IF;
  IF NEW.status <> OLD.status THEN
    IF NOT ((OLD.status, NEW.status) IN (('PENDING', 'CONFIRMED'), ('CONFIRMED', 'PREPARING'), ('PREPARING', 'READY'), ('READY', 'COMPLETED'))
            OR (NEW.status = 'CANCELLED' AND OLD.status IN ('PENDING', 'CONFIRMED', 'PREPARING', 'READY'))) THEN
      PERFORM fail('ORDER_INVALID_TRANSITION', OLD.status || ' -> ' || NEW.status);
    END IF;
    IF NEW.status = 'CANCELLED' THEN
      IF OLD.payment_status NOT IN ('UNPAID', 'FAILED', 'REFUNDED')
         OR EXISTS (SELECT 1 FROM payments WHERE order_id = OLD.id AND status IN ('PENDING', 'PAID')) THEN
        PERFORM fail('ORDER_CANCEL_PAID', 'phải hoàn tiền hoặc hủy giao dịch trước');
      END IF;
      IF EXISTS (SELECT 1 FROM order_items WHERE order_id = OLD.id AND deducted_at IS NOT NULL) THEN
        PERFORM require_permission(NEW.cancel_approved_by, 'ORDER_CANCEL');
      END IF;
    ELSIF NOT EXISTS (SELECT 1 FROM order_items WHERE order_id = OLD.id AND kitchen_status <> 'CANCELLED') THEN
      PERFORM fail('ORDER_EMPTY', 'đơn chưa có món');
    END IF;
    IF NEW.status = 'COMPLETED' THEN NEW.completed_at := now(); END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE OR DELETE ON orders FOR EACH ROW EXECUTE FUNCTION orders_guard();

CREATE FUNCTION award_points(p_order bigint) RETURNS void LANGUAGE plpgsql AS $$
DECLARE o orders; pts bigint;
BEGIN
  SELECT * INTO o FROM orders WHERE id = p_order;
  IF o.customer_id IS NULL OR o.status <> 'COMPLETED' OR o.payment_status <> 'PAID' THEN RETURN; END IF;
  IF EXISTS (SELECT 1 FROM points_ledger WHERE order_id = o.id AND kind = 'EARN') THEN RETURN; END IF;
  UPDATE customers SET total_spent = total_spent + o.total WHERE id = o.customer_id;
  pts := o.total / setting_int('loyalty.vnd_per_point');
  IF pts > 0 THEN INSERT INTO points_ledger (customer_id, order_id, kind, points, reason) VALUES (o.customer_id, o.id, 'EARN', pts, 'Đơn ' || o.code); END IF;
END $$;

CREATE FUNCTION orders_after() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE earned bigint; used bigint; bal bigint;
BEGIN
  IF TG_OP = 'INSERT' OR NEW.status <> OLD.status THEN
    INSERT INTO order_status_history (order_id, old_status, new_status, changed_by)
    VALUES (NEW.id, CASE WHEN TG_OP = 'UPDATE' THEN OLD.status END, NEW.status, current_employee_id());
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
      -- Hoàn toàn bộ: thu lại điểm, tối đa bằng số điểm khách còn.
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
CREATE TRIGGER t_after AFTER INSERT OR UPDATE ON orders FOR EACH ROW EXECUTE FUNCTION orders_after();
CREATE TRIGGER t_append_only BEFORE UPDATE OR DELETE ON order_status_history FOR EACH ROW EXECUTE FUNCTION forbid_change();

-- MÓN TRONG ĐƠN --------------------------------------------------------------------------------
CREATE FUNCTION order_items_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE o orders; p products; v product_variants; t time := (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::time;
BEGIN
  IF TG_OP = 'DELETE' THEN
    PERFORM require_editable_order(OLD.order_id);
    IF OLD.deducted_at IS NOT NULL THEN PERFORM fail('ITEM_STARTED', 'món đã pha, hãy hủy món'); END IF;
    RETURN OLD;
  END IF;
  IF TG_OP = 'INSERT' THEN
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
  IF (NEW.variant_id, NEW.product_name, NEW.variant_name, NEW.station, NEW.base_price) IS DISTINCT FROM (OLD.variant_id, OLD.product_name, OLD.variant_name, OLD.station, OLD.base_price) THEN
    PERFORM fail('ITEM_LOCKED', 'không sửa món và giá đã ghi');
  END IF;
  IF pg_trigger_depth() = 1 AND (NEW.options_price, NEW.deducted_at, NEW.cost_amount) IS DISTINCT FROM (OLD.options_price, OLD.deducted_at, OLD.cost_amount) THEN
    PERFORM fail('ITEM_LOCKED', 'giá tùy chọn và giá vốn do hệ thống tính');
  END IF;
  IF NEW.order_id <> OLD.order_id THEN -- tách hoặc gộp đơn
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
      IF OLD.deducted_at IS NOT NULL THEN PERFORM require_permission(current_employee_id(), 'ORDER_CANCEL'); END IF;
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
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE OR DELETE ON order_items FOR EACH ROW EXECUTE FUNCTION order_items_guard();

CREATE FUNCTION order_items_after() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP <> 'INSERT' AND (TG_OP = 'DELETE' OR NEW.order_id <> OLD.order_id) THEN PERFORM recalc_order(OLD.order_id); END IF;
  IF TG_OP = 'INSERT' THEN PERFORM recalc_order(NEW.order_id);
  ELSIF TG_OP = 'UPDATE' THEN
    IF (NEW.order_id, NEW.line_total, NEW.kitchen_status = 'CANCELLED') IS DISTINCT FROM (OLD.order_id, OLD.line_total, OLD.kitchen_status = 'CANCELLED') THEN
      PERFORM recalc_order(NEW.order_id);
    END IF;
  END IF;
  RETURN NULL;
END $$;
CREATE TRIGGER t_after AFTER INSERT OR UPDATE OR DELETE ON order_items FOR EACH ROW EXECUTE FUNCTION order_items_after();

CREATE FUNCTION item_options_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE i order_items; ov option_values; g option_groups; n int;
BEGIN
  IF TG_OP = 'UPDATE' THEN PERFORM fail('ITEM_LOCKED', 'xóa và thêm lại tùy chọn'); END IF;
  SELECT * INTO i FROM order_items WHERE id = CASE WHEN TG_OP = 'DELETE' THEN OLD.order_item_id ELSE NEW.order_item_id END;
  IF i.id IS NULL THEN RETURN OLD; END IF; -- dòng món đang bị xóa
  PERFORM require_editable_order(i.order_id);
  IF i.deducted_at IS NOT NULL THEN PERFORM fail('ITEM_STARTED', 'món đã pha'); END IF;
  IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
  SELECT * INTO ov FROM option_values WHERE id = NEW.option_value_id;
  SELECT * INTO g FROM option_groups WHERE id = ov.group_id;
  IF NOT ov.is_available THEN PERFORM fail('OPTION_UNAVAILABLE', ov.name || ' đã hết'); END IF;
  IF NOT EXISTS (SELECT 1 FROM product_option_groups pg JOIN product_variants v ON v.product_id = pg.product_id WHERE v.id = i.variant_id AND pg.group_id = g.id) THEN
    PERFORM fail('OPTION_UNAVAILABLE', ov.name || ' không dùng cho món này');
  END IF;
  SELECT count(*) INTO n FROM order_item_options o JOIN option_values x ON x.id = o.option_value_id WHERE o.order_item_id = i.id AND x.group_id = g.id;
  IF n >= g.max_select THEN PERFORM fail('OPTION_LIMIT', g.name || ' chỉ chọn tối đa ' || g.max_select); END IF;
  NEW.name := ov.name; NEW.price := ov.price;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE OR DELETE ON order_item_options FOR EACH ROW EXECUTE FUNCTION item_options_guard();

CREATE FUNCTION item_options_after() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE iid bigint := CASE WHEN TG_OP = 'DELETE' THEN OLD.order_item_id ELSE NEW.order_item_id END;
BEGIN
  UPDATE order_items SET options_price = (SELECT coalesce(sum(price), 0) FROM order_item_options WHERE order_item_id = iid) WHERE id = iid;
  RETURN NULL;
END $$;
CREATE TRIGGER t_after AFTER INSERT OR DELETE ON order_item_options FOR EACH ROW EXECUTE FUNCTION item_options_after();

-- KHUYẾN MÃI -----------------------------------------------------------------------------------
CREATE FUNCTION order_discounts_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE o orders; p promotions; ts timestamp := now() AT TIME ZONE 'Asia/Ho_Chi_Minh'; tier membership_tiers; spent bigint; n int; rr reward_redemptions;
BEGIN
  IF TG_OP = 'UPDATE' THEN
    IF pg_trigger_depth() = 1 THEN PERFORM fail('DISCOUNT_LOCKED', 'xóa và áp dụng lại'); END IF;
    RETURN NEW;
  END IF;
  o := require_editable_order(CASE WHEN TG_OP = 'DELETE' THEN OLD.order_id ELSE NEW.order_id END);
  IF TG_OP = 'DELETE' THEN
    IF OLD.promotion_id IS NOT NULL THEN UPDATE promotions SET used_count = used_count - 1 WHERE id = OLD.promotion_id; END IF;
    UPDATE reward_redemptions SET used_order_id = NULL, used_at = NULL WHERE id = OLD.redemption_id;
    RETURN OLD;
  END IF;
  SELECT total_spent INTO spent FROM customers WHERE id = o.customer_id;
  IF NEW.kind = 'MANUAL' THEN
    PERFORM require_permission(NEW.approved_by, 'ORDER_DISCOUNT');
    RETURN NEW;
  END IF;
  IF NEW.kind = 'REWARD' THEN -- phiếu quà khách đã đổi bằng điểm; VOUCHER dùng giá trị khai báo, quà món dùng giá món do backend gửi
    SELECT * INTO rr FROM reward_redemptions WHERE id = NEW.redemption_id FOR UPDATE;
    IF rr.used_at IS NOT NULL THEN PERFORM fail('REWARD_INVALID', 'phiếu đã dùng'); END IF;
    SELECT least(coalesce(value, NEW.amount), o.subtotal) INTO NEW.amount FROM rewards WHERE id = rr.reward_id;
    UPDATE reward_redemptions SET used_order_id = o.id, used_at = now() WHERE id = rr.id;
    RETURN NEW;
  END IF;
  IF EXISTS (SELECT 1 FROM order_discounts d LEFT JOIN promotions x ON x.id = d.promotion_id
             WHERE d.order_id = o.id AND d.kind = 'PROMOTION' AND NOT x.stackable) THEN
    PERFORM fail('PROMO_NOT_STACKABLE', 'đơn đã có ưu đãi không dùng chung');
  END IF;
  IF NEW.kind = 'TIER' THEN
    IF o.customer_id IS NULL THEN PERFORM fail('PROMO_TIER', 'đơn chưa có khách'); END IF;
    tier := customer_tier(spent);
    NEW.amount := o.subtotal * tier.discount_percent / 100;
    RETURN NEW;
  END IF;
  SELECT * INTO p FROM promotions WHERE id = NEW.promotion_id FOR UPDATE; -- tuần tự hóa lượt cuối
  IF NOT p.is_active OR now() < p.starts_at OR now() >= p.ends_at THEN PERFORM fail('PROMO_EXPIRED', 'ngoài thời gian áp dụng'); END IF;
  IF p.weekdays IS NOT NULL AND NOT (extract(isodow FROM ts)::int = ANY (p.weekdays)) THEN PERFORM fail('PROMO_EXPIRED', 'không áp dụng hôm nay'); END IF;
  IF p.time_from IS NOT NULL AND NOT (ts::time >= p.time_from AND ts::time < p.time_to) THEN PERFORM fail('PROMO_EXPIRED', 'ngoài khung giờ'); END IF;
  IF p.usage_limit IS NOT NULL AND p.used_count >= p.usage_limit THEN PERFORM fail('PROMO_USED_UP', 'đã hết lượt'); END IF;
  IF (o.channel = 'DINE_IN' AND NOT p.for_dine_in) OR (o.channel = 'TAKEAWAY' AND NOT p.for_takeaway) THEN PERFORM fail('PROMO_NOT_APPLICABLE', 'không áp dụng cho kênh này'); END IF;
  IF p.min_tier_id IS NOT NULL AND coalesce(spent, -1) < (SELECT min_spent FROM membership_tiers WHERE id = p.min_tier_id) THEN PERFORM fail('PROMO_TIER', 'chưa đủ hạng'); END IF;
  IF p.per_customer_limit IS NOT NULL THEN
    IF o.customer_id IS NULL THEN PERFORM fail('PROMO_TIER', 'cần khách thành viên'); END IF;
    SELECT count(*) INTO n FROM order_discounts d JOIN orders x ON x.id = d.order_id
    WHERE d.promotion_id = p.id AND x.customer_id = o.customer_id AND x.status <> 'CANCELLED';
    IF n >= p.per_customer_limit THEN PERFORM fail('PROMO_USED_UP', 'khách đã dùng hết lượt'); END IF;
  END IF;
  IF NOT p.stackable AND EXISTS (SELECT 1 FROM order_discounts WHERE order_id = o.id AND kind NOT IN ('MANUAL', 'REWARD')) THEN
    PERFORM fail('PROMO_NOT_STACKABLE', 'không dùng chung với ưu đãi khác');
  END IF;
  NEW.amount := promotion_amount(o.id, p.id, NEW.amount);
  UPDATE promotions SET used_count = used_count + 1 WHERE id = p.id;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE OR DELETE ON order_discounts FOR EACH ROW EXECUTE FUNCTION order_discounts_guard();

CREATE FUNCTION order_discounts_after() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  PERFORM recalc_order(CASE WHEN TG_OP = 'DELETE' THEN OLD.order_id ELSE NEW.order_id END);
  RETURN NULL;
END $$;
CREATE TRIGGER t_after AFTER INSERT OR DELETE ON order_discounts FOR EACH ROW EXECUTE FUNCTION order_discounts_after();

-- THANH TOÁN -----------------------------------------------------------------------------------
CREATE FUNCTION payments_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE o orders; committed bigint;
BEGIN
  IF TG_OP = 'DELETE' THEN PERFORM fail('PAYMENT_LOCKED', 'không xóa giao dịch'); END IF;
  IF TG_OP = 'INSERT' THEN
    SELECT * INTO o FROM orders WHERE id = NEW.order_id FOR UPDATE;
    IF o.status = 'CANCELLED' THEN PERFORM fail('ORDER_CANCELLED', 'không thu tiền đơn đã hủy'); END IF;
    IF NOT EXISTS (SELECT 1 FROM order_items WHERE order_id = o.id AND kitchen_status <> 'CANCELLED') THEN PERFORM fail('ORDER_EMPTY', 'đơn chưa có món'); END IF;
    IF NEW.status NOT IN ('PENDING', 'PAID') THEN PERFORM fail('PAYMENT_LOCKED', 'trạng thái ban đầu không hợp lệ'); END IF;
    SELECT coalesce(sum(amount), 0) INTO committed FROM payments WHERE order_id = o.id AND status IN ('PENDING', 'PAID', 'REFUNDED');
    IF committed + NEW.amount > o.total THEN PERFORM fail('PAYMENT_EXCEEDS_TOTAL', 'vượt số cần thu'); END IF;
    IF NEW.cash_shift_id IS NOT NULL THEN PERFORM require_open_shift(NEW.cash_shift_id); END IF;
    NEW.received_by := coalesce(NEW.received_by, current_employee_id());
  ELSE
    SELECT * INTO o FROM orders WHERE id = OLD.order_id FOR UPDATE;
    IF (NEW.order_id, NEW.method, NEW.amount, NEW.tendered, NEW.cash_shift_id, NEW.received_by, NEW.created_at)
       IS DISTINCT FROM (OLD.order_id, OLD.method, OLD.amount, OLD.tendered, OLD.cash_shift_id, OLD.received_by, OLD.created_at)
       OR (OLD.status <> 'PENDING' AND (NEW.external_ref, NEW.paid_at) IS DISTINCT FROM (OLD.external_ref, OLD.paid_at)) THEN
      PERFORM fail('PAYMENT_LOCKED', 'không sửa giao dịch');
    END IF;
    IF NEW.status <> OLD.status AND NOT (
         (OLD.status = 'PENDING' AND NEW.status IN ('PAID', 'FAILED'))
         OR (OLD.status = 'PAID' AND NEW.status = 'REFUNDED' AND pg_trigger_depth() > 1)) THEN
      PERFORM fail('PAYMENT_INVALID_TRANSITION', OLD.status || ' -> ' || NEW.status);
    END IF;
    IF OLD.status = 'PENDING' AND NEW.status = 'PAID' THEN
      IF o.status = 'CANCELLED' THEN PERFORM fail('ORDER_CANCELLED', 'đơn đã hủy'); END IF;
      IF NEW.cash_shift_id IS NOT NULL THEN PERFORM require_open_shift(NEW.cash_shift_id); END IF;
    END IF;
  END IF;
  IF NEW.status = 'PAID' AND NEW.paid_at IS NULL THEN NEW.paid_at := now(); END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE OR DELETE ON payments FOR EACH ROW EXECUTE FUNCTION payments_guard();

CREATE FUNCTION payments_after() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN PERFORM refresh_payment_status(NEW.order_id); RETURN NULL; END $$;
CREATE TRIGGER t_after AFTER INSERT OR UPDATE ON payments FOR EACH ROW EXECUTE FUNCTION payments_after();

CREATE FUNCTION refunds_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE p payments; done bigint;
BEGIN
  SELECT * INTO p FROM payments WHERE id = NEW.payment_id;
  PERFORM 1 FROM orders WHERE id = p.order_id FOR UPDATE; -- cùng thứ tự khóa với payments_guard
  SELECT * INTO p FROM payments WHERE id = NEW.payment_id FOR UPDATE;
  IF p.status <> 'PAID' THEN PERFORM fail('REFUND_INVALID', 'giao dịch chưa thu hoặc đã hoàn hết'); END IF;
  SELECT coalesce(sum(amount), 0) INTO done FROM payment_refunds WHERE payment_id = p.id;
  IF done + NEW.amount > p.amount THEN PERFORM fail('REFUND_EXCEEDS', 'vượt số đã thu'); END IF;
  IF NEW.order_item_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM order_items WHERE id = NEW.order_item_id AND order_id = p.order_id) THEN
    PERFORM fail('REFUND_INVALID', 'món không thuộc đơn');
  END IF;
  PERFORM require_permission(NEW.approved_by, 'ORDER_REFUND');
  IF NEW.cash_shift_id IS NOT NULL THEN PERFORM require_open_shift(NEW.cash_shift_id); END IF;
  NEW.created_by := coalesce(NEW.created_by, current_employee_id());
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT ON payment_refunds FOR EACH ROW EXECUTE FUNCTION refunds_guard();
CREATE TRIGGER t_append_only BEFORE UPDATE OR DELETE ON payment_refunds FOR EACH ROW EXECUTE FUNCTION forbid_change();

CREATE FUNCTION refunds_after() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE p payments;
BEGIN
  SELECT * INTO p FROM payments WHERE id = NEW.payment_id;
  IF (SELECT sum(amount) FROM payment_refunds WHERE payment_id = p.id) = p.amount THEN
    UPDATE payments SET status = 'REFUNDED' WHERE id = p.id;
  END IF;
  RETURN NULL;
END $$;
CREATE TRIGGER t_after AFTER INSERT ON payment_refunds FOR EACH ROW EXECUTE FUNCTION refunds_after();

-- ĐIỂM -----------------------------------------------------------------------------------------
CREATE FUNCTION points_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE bal bigint; o orders;
BEGIN
  IF NEW.kind IN ('EARN', 'REVERSE') AND pg_trigger_depth() = 1 THEN PERFORM fail('POINTS_DERIVED', 'điểm cộng do hệ thống ghi'); END IF;
  IF NEW.kind = 'REDEEM_ORDER' THEN
    o := require_editable_order(NEW.order_id);
    IF o.customer_id IS DISTINCT FROM NEW.customer_id THEN PERFORM fail('POINTS_INVALID', 'đơn không thuộc khách này'); END IF;
  END IF;
  SELECT points_balance INTO bal FROM customers WHERE id = NEW.customer_id FOR UPDATE;
  IF bal + NEW.points < 0 THEN PERFORM fail('POINTS_INSUFFICIENT', 'khách chỉ còn ' || bal || ' điểm'); END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT ON points_ledger FOR EACH ROW EXECUTE FUNCTION points_guard();
CREATE TRIGGER t_append_only BEFORE UPDATE OR DELETE ON points_ledger FOR EACH ROW EXECUTE FUNCTION forbid_change();

CREATE FUNCTION points_after() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  UPDATE customers SET points_balance = points_balance + NEW.points WHERE id = NEW.customer_id;
  IF NEW.kind = 'REDEEM_ORDER' THEN
    UPDATE orders SET points_used = -NEW.points, points_discount = -NEW.points * setting_int('loyalty.vnd_per_point_redeemed') WHERE id = NEW.order_id;
    PERFORM refresh_payment_status(NEW.order_id);
  END IF;
  RETURN NULL;
END $$;
CREATE TRIGGER t_after AFTER INSERT ON points_ledger FOR EACH ROW EXECUTE FUNCTION points_after();

CREATE FUNCTION customers_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.points_balance <> 0 OR NEW.total_spent <> 0 THEN PERFORM fail('POINTS_DERIVED', 'khách mới bắt đầu từ 0'); END IF;
  ELSIF pg_trigger_depth() = 1 AND (NEW.points_balance, NEW.total_spent) IS DISTINCT FROM (OLD.points_balance, OLD.total_spent) THEN
    PERFORM fail('POINTS_DERIVED', 'điểm và chi tiêu do hệ thống tính');
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE ON customers FOR EACH ROW EXECUTE FUNCTION customers_guard();

CREATE FUNCTION reward_redemptions_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE r rewards;
BEGIN
  IF TG_OP = 'INSERT' THEN
    SELECT * INTO r FROM rewards WHERE id = NEW.reward_id;
    IF NOT r.is_active THEN PERFORM fail('REWARD_INVALID', 'quà đã ngừng'); END IF;
    NEW.expires_at := now() + make_interval(days => r.valid_days);
    INSERT INTO points_ledger (customer_id, kind, points, reason) VALUES (NEW.customer_id, 'REDEEM_REWARD', -r.points_cost, r.name);
  ELSE
    IF (NEW.reward_id, NEW.customer_id, NEW.code, NEW.expires_at) IS DISTINCT FROM (OLD.reward_id, OLD.customer_id, OLD.code, OLD.expires_at) THEN
      PERFORM fail('REWARD_INVALID', 'không sửa phiếu quà');
    END IF;
    IF pg_trigger_depth() = 1 THEN PERFORM fail('REWARD_INVALID', 'phiếu chỉ dùng qua đơn'); END IF;
    IF NEW.used_at IS NOT NULL AND now() > OLD.expires_at THEN PERFORM fail('REWARD_INVALID', 'phiếu hết hạn'); END IF;
    IF NEW.used_order_id IS NOT NULL AND (SELECT customer_id FROM orders WHERE id = NEW.used_order_id) IS DISTINCT FROM OLD.customer_id THEN
      PERFORM fail('REWARD_INVALID', 'phiếu của khách khác');
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE ON reward_redemptions FOR EACH ROW EXECUTE FUNCTION reward_redemptions_guard();

-- HÓA ĐƠN ĐIỆN TỬ ------------------------------------------------------------------------------
CREATE FUNCTION einvoices_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN PERFORM fail('EINVOICE_LOCKED', 'không xóa hóa đơn'); END IF;
  IF TG_OP = 'INSERT' THEN
    IF (SELECT payment_status FROM orders WHERE id = NEW.order_id) NOT IN ('PAID', 'REFUNDED') THEN PERFORM fail('EINVOICE_UNPAID', 'đơn chưa thanh toán'); END IF;
  ELSIF OLD.status = 'ADJUSTED' OR (OLD.status = 'ISSUED' AND (NEW.status NOT IN ('ADJUSTED')
      OR (NEW.order_id, NEW.invoice_number, NEW.tax_authority_code, NEW.amount, NEW.buyer_name, NEW.buyer_tax_code, NEW.issued_at)
         IS DISTINCT FROM (OLD.order_id, OLD.invoice_number, OLD.tax_authority_code, OLD.amount, OLD.buyer_name, OLD.buyer_tax_code, OLD.issued_at))) THEN
    PERFORM fail('EINVOICE_LOCKED', 'hóa đơn đã phát hành, hãy lập hóa đơn điều chỉnh');
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE OR DELETE ON einvoices FOR EACH ROW EXECUTE FUNCTION einvoices_guard();
