-- Giữ dữ liệu bàn lịch sử; đơn mới tại quán không bắt buộc có bàn.
ALTER TABLE orders DROP CONSTRAINT order_table_rule;
ALTER TABLE orders ADD CONSTRAINT order_table_rule
  CHECK (channel <> 'TAKEAWAY' OR table_id IS NULL);

-- Đơn tại quán cũ có thể chưa có số gọi; đơn mới đều được cấp số.
ALTER TABLE orders DROP CONSTRAINT order_queue_rule;
ALTER TABLE orders ADD CONSTRAINT order_queue_rule
  CHECK (channel <> 'TAKEAWAY' OR queue_number IS NOT NULL);

-- Trigger chạy sau t_guard: dùng chung bộ đếm với đơn mang đi để không trùng số.
CREATE FUNCTION assign_dine_in_queue_number() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF NEW.channel = 'DINE_IN' AND NEW.queue_number IS NULL THEN
    NEW.queue_number := next_queue_number(NEW.business_date);
  END IF;
  RETURN NEW;
END $$;

CREATE TRIGGER t_queue_dine_in BEFORE INSERT ON orders
FOR EACH ROW EXECUTE FUNCTION assign_dine_in_queue_number();
