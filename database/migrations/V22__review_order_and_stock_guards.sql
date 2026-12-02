-- Đổi chủ đơn làm vô hiệu mọi liên kết cũ, kể cả khi thay đổi đến từ SQL.
CREATE FUNCTION rotate_order_guest_token() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF NEW.customer_id IS DISTINCT FROM OLD.customer_id THEN
    NEW.guest_token := gen_random_uuid();
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_rotate_guest_token BEFORE UPDATE OF customer_id ON orders
  FOR EACH ROW EXECUTE FUNCTION rotate_order_guest_token();
GRANT EXECUTE ON FUNCTION rotate_order_guest_token() TO cafe_app;

-- Giữ nguyên số đếm và tập dòng sau khi đã gửi, kể cả truy cập trực tiếp SQL.
-- Khóa hàng phiếu đồng bộ với transaction gửi và cập nhật.
CREATE FUNCTION guard_submitted_count_lines() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE d stock_documents; did bigint;
BEGIN
  did := CASE WHEN TG_OP = 'DELETE' THEN OLD.document_id ELSE NEW.document_id END;
  SELECT * INTO d FROM stock_documents WHERE id = did FOR SHARE;
  IF d.kind = 'COUNT' AND d.status <> 'DRAFT' THEN
    PERFORM fail('STOCK_DOC_LOCKED', 'phiếu kiểm đã gửi; dùng phiếu điều chỉnh có lý do');
  END IF;
  RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END $$;
CREATE TRIGGER t_count_submitted_guard BEFORE INSERT OR UPDATE OR DELETE ON stock_document_lines
  FOR EACH ROW EXECUTE FUNCTION guard_submitted_count_lines();
GRANT EXECUTE ON FUNCTION guard_submitted_count_lines() TO cafe_app;

CREATE FUNCTION guard_count_status() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF OLD.kind = 'COUNT' AND OLD.status = 'SUBMITTED' AND NEW.status = 'DRAFT' THEN
    PERFORM fail('STOCK_DOC_LOCKED', 'phiếu kiểm đã gửi không trở lại nháp');
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_count_status_guard BEFORE UPDATE ON stock_documents
  FOR EACH ROW EXECUTE FUNCTION guard_count_status();
GRANT EXECUTE ON FUNCTION guard_count_status() TO cafe_app;

-- Nhật ký điều chỉnh lưu tồn trước/sau và lý do, không ghi snapshot kiểm mù.
-- apply_stock ghi movement trước khi cập nhật ingredients, dưới cùng khóa hàng.
CREATE FUNCTION audit_stock_adjustment() RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER
SET search_path = public, pg_temp AS $$
DECLARE before_qty numeric; why text;
BEGIN
  IF NEW.kind = 'ADJUSTMENT' THEN
    SELECT on_hand INTO before_qty FROM ingredients WHERE id = NEW.ingredient_id;
    SELECT d.reason INTO why FROM stock_document_lines l
      JOIN stock_documents d ON d.id = l.document_id WHERE l.id = NEW.document_line_id;
    INSERT INTO audit_log (employee_id, customer_id, action, module, record_id, old_value, new_value, ip, device)
    VALUES (current_employee_id(), current_customer_id(), 'UPDATE', 'stock_adjustment', NEW.id::text,
      jsonb_build_object('ingredient_id', NEW.ingredient_id, 'on_hand', before_qty),
      jsonb_build_object('ingredient_id', NEW.ingredient_id, 'on_hand', before_qty + NEW.quantity,
                         'reason', why, 'document_line_id', NEW.document_line_id),
      nullif(current_setting('app.ip', true), '')::inet, nullif(current_setting('app.device', true), ''));
  END IF;
  RETURN NULL;
END $$;
CREATE TRIGGER t_audit_adjustment AFTER INSERT ON stock_movements
  FOR EACH ROW EXECUTE FUNCTION audit_stock_adjustment();
GRANT EXECUTE ON FUNCTION audit_stock_adjustment() TO cafe_app;
