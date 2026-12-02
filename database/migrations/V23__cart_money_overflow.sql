-- Tỷ lệ không âm: nhân numeric rồi chia và floor trước khi ép bigint.
CREATE OR REPLACE FUNCTION promotion_amount_for_cart(p promotions, sub bigint, base bigint, requested bigint)
RETURNS bigint LANGUAGE plpgsql STABLE AS $$
DECLARE amt numeric;
BEGIN
  IF sub < p.min_order THEN PERFORM fail('PROMO_MIN_ORDER', 'đơn chưa đủ giá trị tối thiểu'); END IF;
  IF base = 0 THEN PERFORM fail('PROMO_NOT_APPLICABLE', 'đơn không có món được áp dụng'); END IF;
  amt := CASE p.kind WHEN 'PERCENT' THEN div(base::numeric * p.value, 100)
         WHEN 'FIXED' THEN p.value ELSE coalesce(requested, 0) END;
  RETURN least(amt, base, coalesce(p.max_discount, amt))::bigint;
END $$;

CREATE OR REPLACE FUNCTION recalc_order(p_order bigint) RETURNS void LANGUAGE plpgsql AS $$
DECLARE sub bigint; disc bigint; pct int;
BEGIN
  SELECT coalesce(sum(line_total), 0) INTO sub FROM order_items WHERE order_id = p_order AND kitchen_status <> 'CANCELLED';
  SELECT (customer_tier(c.total_spent)).discount_percent INTO pct FROM orders o JOIN customers c ON c.id = o.customer_id WHERE o.id = p_order;
  UPDATE order_discounts SET amount = div(sub::numeric * coalesce(pct, 0), 100)::bigint WHERE order_id = p_order AND kind = 'TIER';
  UPDATE order_discounts d SET amount = promotion_amount(p_order, d.promotion_id, d.amount) WHERE order_id = p_order AND kind = 'PROMOTION';
  SELECT coalesce(sum(amount), 0) INTO disc FROM order_discounts WHERE order_id = p_order;
  UPDATE orders SET subtotal = sub, discount_amount = disc WHERE id = p_order AND (subtotal, discount_amount) IS DISTINCT FROM (sub, disc);
  PERFORM refresh_payment_status(p_order);
END $$;

CREATE OR REPLACE FUNCTION order_discounts_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE o orders; p promotions; tier membership_tiers; spent bigint; rr reward_redemptions;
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
  IF NEW.kind = 'MANUAL' THEN
    PERFORM require_permission(NEW.approved_by, 'ORDER_DISCOUNT');
    RETURN NEW;
  END IF;
  IF NEW.kind = 'REWARD' THEN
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
    SELECT total_spent INTO spent FROM customers WHERE id = o.customer_id;
    tier := customer_tier(spent);
    NEW.amount := div(o.subtotal::numeric * tier.discount_percent, 100)::bigint;
    RETURN NEW;
  END IF;
  SELECT * INTO p FROM promotions WHERE id = NEW.promotion_id FOR UPDATE;
  PERFORM validate_cart_promotion(p, o.channel, o.customer_id);
  IF NOT p.stackable AND EXISTS (SELECT 1 FROM order_discounts WHERE order_id = o.id AND kind NOT IN ('MANUAL', 'REWARD')) THEN
    PERFORM fail('PROMO_NOT_STACKABLE', 'không dùng chung với ưu đãi khác');
  END IF;
  NEW.amount := promotion_amount(o.id, p.id, NEW.amount);
  UPDATE promotions SET used_count = used_count + 1 WHERE id = p.id;
  RETURN NEW;
END $$;

GRANT EXECUTE ON FUNCTION promotion_amount_for_cart(promotions, bigint, bigint, bigint) TO cafe_app;
GRANT EXECUTE ON FUNCTION recalc_order(bigint) TO cafe_app;
GRANT EXECUTE ON FUNCTION order_discounts_guard() TO cafe_app;
