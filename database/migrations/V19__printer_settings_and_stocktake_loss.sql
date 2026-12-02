INSERT INTO settings (key, value, description) VALUES
  ('printer.receipt_name', 'null', 'Tên máy in hóa đơn'),
  ('printer.paper_width_mm', '80', 'Khổ giấy máy in hóa đơn, 58 hoặc 80 mm'),
  ('printer.auto_print_on_payment', 'false', 'Tự in hóa đơn khi thanh toán'),
  ('printer.kitchen_name', 'null', 'Tên máy in pha chế'),
  ('inventory.stocktake_loss_limit_percent', '2', 'Định mức hao hụt theo giá trị cho một phiếu kiểm kho, %');

ALTER TABLE stock_document_lines ADD COLUMN count_system_value bigint CHECK (count_system_value >= 0);

-- Chụp giá trị tồn VND và số tồn từ cùng một hàng nguyên liệu. Phiếu cũ không có giá trị tại lúc đếm.
-- Trigger t_stocktake_snapshot chạy sau t_guard; sửa số đếm không làm đổi mốc so sánh.
CREATE FUNCTION capture_stocktake_value() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  NEW.count_system_value := NULL;
  IF NEW.system_quantity IS NOT NULL THEN
    IF TG_OP = 'UPDATE' AND NEW.ingredient_id = OLD.ingredient_id THEN
      NEW.count_system_value := OLD.count_system_value;
    ELSE
      SELECT on_hand, CASE WHEN on_hand > 0 THEN greatest(stock_value, 0) ELSE 0 END
      INTO NEW.system_quantity, NEW.count_system_value
      FROM ingredients WHERE id = NEW.ingredient_id;
    END IF;
  END IF;
  RETURN NEW;
END $$;

CREATE TRIGGER t_stocktake_snapshot BEFORE INSERT OR UPDATE ON stock_document_lines
  FOR EACH ROW EXECUTE FUNCTION capture_stocktake_value();
GRANT EXECUTE ON FUNCTION capture_stocktake_value() TO cafe_app;
