-- Tính tiền giảm chung cho giỏ báo giá và đơn đã ghi. Chia số nguyên làm tròn xuống
-- đến đồng; chỉ phần giá trị của món thuộc phạm vi được giảm.
CREATE FUNCTION promotion_amount_for_cart(p promotions, sub bigint, base bigint, requested bigint)
RETURNS bigint LANGUAGE plpgsql STABLE AS $$
DECLARE amt bigint;
BEGIN
  IF sub < p.min_order THEN PERFORM fail('PROMO_MIN_ORDER', 'đơn chưa đủ giá trị tối thiểu'); END IF;
  IF base = 0 THEN PERFORM fail('PROMO_NOT_APPLICABLE', 'đơn không có món được áp dụng'); END IF;
  amt := CASE p.kind WHEN 'PERCENT' THEN base * p.value / 100 WHEN 'FIXED' THEN p.value ELSE coalesce(requested, 0) END;
  RETURN least(amt, base, coalesce(p.max_discount, amt));
END $$;

CREATE OR REPLACE FUNCTION promotion_amount(p_order bigint, p_promo bigint, p_requested bigint)
RETURNS bigint LANGUAGE plpgsql STABLE AS $$
DECLARE p promotions; base bigint; sub bigint; limited boolean;
BEGIN
  SELECT * INTO p FROM promotions WHERE id = p_promo;
  SELECT coalesce(sum(line_total), 0) INTO sub FROM order_items WHERE order_id = p_order AND kitchen_status <> 'CANCELLED';
  limited := EXISTS (SELECT 1 FROM promotion_products WHERE promotion_id = p.id)
          OR EXISTS (SELECT 1 FROM promotion_categories WHERE promotion_id = p.id);
  SELECT coalesce(sum(i.line_total), 0) INTO base
  FROM order_items i JOIN product_variants v ON v.id = i.variant_id JOIN products pr ON pr.id = v.product_id
  WHERE i.order_id = p_order AND i.kitchen_status <> 'CANCELLED' AND (NOT limited
    OR EXISTS (SELECT 1 FROM promotion_products x WHERE x.promotion_id = p.id AND x.product_id = pr.id)
    OR EXISTS (SELECT 1 FROM promotion_categories x WHERE x.promotion_id = p.id AND x.category_id = pr.category_id));
  RETURN promotion_amount_for_cart(p, sub, base, p_requested);
END $$;

GRANT EXECUTE ON FUNCTION promotion_amount_for_cart(promotions, bigint, bigint, bigint) TO cafe_app;

-- Cùng điều kiện áp mã cho báo giá chỉ đọc và trigger ghi đơn. Chỉ trigger khóa và giữ lượt.
CREATE FUNCTION validate_cart_promotion(p promotions, p_channel text, p_customer bigint)
RETURNS void LANGUAGE plpgsql STABLE AS $$
DECLARE ts timestamp := now() AT TIME ZONE 'Asia/Ho_Chi_Minh'; spent bigint; n int;
BEGIN
  IF NOT p.is_active OR now() < p.starts_at OR now() >= p.ends_at THEN PERFORM fail('PROMO_EXPIRED', 'ngoài thời gian áp dụng'); END IF;
  IF p.weekdays IS NOT NULL AND NOT (extract(isodow FROM ts)::int = ANY (p.weekdays)) THEN PERFORM fail('PROMO_EXPIRED', 'không áp dụng hôm nay'); END IF;
  IF p.time_from IS NOT NULL AND NOT (ts::time >= p.time_from AND ts::time < p.time_to) THEN PERFORM fail('PROMO_EXPIRED', 'ngoài khung giờ'); END IF;
  IF p.usage_limit IS NOT NULL AND p.used_count >= p.usage_limit THEN PERFORM fail('PROMO_USED_UP', 'đã hết lượt'); END IF;
  IF (p_channel = 'DINE_IN' AND NOT p.for_dine_in) OR (p_channel = 'TAKEAWAY' AND NOT p.for_takeaway) THEN PERFORM fail('PROMO_NOT_APPLICABLE', 'không áp dụng cho kênh này'); END IF;
  SELECT total_spent INTO spent FROM customers WHERE id = p_customer;
  IF p.min_tier_id IS NOT NULL AND coalesce(spent, -1) < (SELECT min_spent FROM membership_tiers WHERE id = p.min_tier_id) THEN PERFORM fail('PROMO_TIER', 'chưa đủ hạng'); END IF;
  IF p.per_customer_limit IS NOT NULL THEN
    IF p_customer IS NULL THEN PERFORM fail('PROMO_TIER', 'cần khách thành viên'); END IF;
    SELECT count(*) INTO n FROM order_discounts d JOIN orders x ON x.id = d.order_id
    WHERE d.promotion_id = p.id AND x.customer_id = p_customer AND x.status <> 'CANCELLED';
    IF n >= p.per_customer_limit THEN PERFORM fail('PROMO_USED_UP', 'khách đã dùng hết lượt'); END IF;
  END IF;
END $$;

GRANT EXECUTE ON FUNCTION validate_cart_promotion(promotions, text, bigint) TO cafe_app;

CREATE FUNCTION quote_cart_promotion(p promotions, channel text, customer bigint,
                                     subtotal bigint, applicable bigint, requested bigint)
RETURNS bigint LANGUAGE plpgsql STABLE AS $$
BEGIN
  PERFORM validate_cart_promotion(p, channel, customer);
  RETURN promotion_amount_for_cart(p, subtotal, applicable, requested);
END $$;

GRANT EXECUTE ON FUNCTION quote_cart_promotion(promotions, text, bigint, bigint, bigint, bigint) TO cafe_app;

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
    NEW.amount := o.subtotal * tier.discount_percent / 100;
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
