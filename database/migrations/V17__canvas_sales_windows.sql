-- Dùng lại hai cột time trên products: mỗi món có một khung hằng ngày.
-- Hai đầu đều bao gồm; NULL bỏ giới hạn đầu tương ứng để giữ hành vi dữ liệu cũ.
CREATE FUNCTION product_sale_window_open(sale_from time, sale_to time, shop_time time)
RETURNS boolean LANGUAGE sql IMMUTABLE AS $$
  SELECT (sale_from IS NULL OR shop_time >= sale_from)
     AND (sale_to IS NULL OR shop_time <= sale_to)
$$;

GRANT EXECUTE ON FUNCTION product_sale_window_open(time, time, time) TO cafe_app;

-- Cùng một quy tắc cho menu và trigger. Giữ khóa FOR SHARE và các bất biến của V11.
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
    IF (o.channel = 'DINE_IN' AND NOT p.sell_dine_in) OR (o.channel = 'TAKEAWAY' AND NOT p.sell_takeaway) THEN
      PERFORM fail('PRODUCT_UNAVAILABLE', p.name || ' không bán ở kênh này');
    END IF;
    IF NOT product_sale_window_open(p.available_from, p.available_to, t) THEN
      PERFORM fail('PRODUCT_OUTSIDE_SALE_WINDOW', p.name || ' không bán ngoài khung giờ đã đặt');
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

CREATE INDEX ON order_status_history (changed_at) WHERE new_status = 'CANCELLED';
