-- Kho. Giá trị tồn là số nguyên VND; giá vốn bình quân = stock_value / on_hand.
CREATE TABLE ingredients (
  id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code           text NOT NULL UNIQUE,
  name           text NOT NULL UNIQUE,
  kind           text NOT NULL CHECK (kind IN ('RAW', 'PACKAGING', 'SEMI_FINISHED', 'RESALE')),
  unit           text NOT NULL CHECK (unit IN ('g', 'ml', 'pcs')),
  on_hand        numeric(14,3) NOT NULL DEFAULT 0, -- được âm khi bán thiếu hàng
  stock_value    bigint NOT NULL DEFAULT 0,
  last_unit_cost numeric(14,4) NOT NULL DEFAULT 0 CHECK (last_unit_cost >= 0),
  min_stock      numeric(14,3) NOT NULL DEFAULT 0 CHECK (min_stock >= 0),
  waste_limit_percent numeric(5,2) NOT NULL DEFAULT 0 CHECK (waste_limit_percent >= 0),
  is_active      boolean NOT NULL DEFAULT true
);

CREATE TABLE purchase_units (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  ingredient_id bigint NOT NULL REFERENCES ingredients,
  name          text NOT NULL,
  factor        numeric(14,3) NOT NULL CHECK (factor > 0), -- số đơn vị kho trong một đơn vị nhập
  UNIQUE (ingredient_id, name),
  UNIQUE (id, ingredient_id)
);

CREATE TABLE recipe_items (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  variant_id    bigint NOT NULL REFERENCES product_variants ON DELETE CASCADE,
  ingredient_id bigint NOT NULL REFERENCES ingredients,
  quantity      numeric(12,3) NOT NULL CHECK (quantity > 0),
  applies_to    text NOT NULL DEFAULT 'ALL' CHECK (applies_to IN ('ALL', 'DINE_IN', 'TAKEAWAY')),
  UNIQUE (variant_id, ingredient_id, applies_to)
);

CREATE TABLE option_recipe_items (
  option_value_id bigint NOT NULL REFERENCES option_values ON DELETE CASCADE,
  ingredient_id   bigint NOT NULL REFERENCES ingredients,
  quantity        numeric(12,3) NOT NULL CHECK (quantity > 0),
  PRIMARY KEY (option_value_id, ingredient_id)
);

-- Ví dụ: chọn 50% đường thì lượng đường trong công thức nhân 50%.
CREATE TABLE option_scales (
  option_value_id bigint NOT NULL REFERENCES option_values ON DELETE CASCADE,
  ingredient_id   bigint NOT NULL REFERENCES ingredients,
  percent         int NOT NULL CHECK (percent BETWEEN 0 AND 300),
  PRIMARY KEY (option_value_id, ingredient_id)
);

CREATE TABLE suppliers (
  id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name      text NOT NULL UNIQUE,
  phone     text,
  tax_code  text,
  supplies  text,
  payment_term_days int NOT NULL DEFAULT 0 CHECK (payment_term_days >= 0),
  is_active boolean NOT NULL DEFAULT true
);

CREATE SEQUENCE stock_document_seq START 1001;

CREATE TABLE stock_documents (
  id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code         text NOT NULL UNIQUE DEFAULT 'PK-' || nextval('stock_document_seq'),
  kind         text NOT NULL CHECK (kind IN ('RECEIPT', 'RETURN', 'COUNT', 'WASTE', 'ADJUSTMENT')),
  status       text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'SUBMITTED', 'POSTED', 'CANCELLED')),
  supplier_id  bigint REFERENCES suppliers,
  invoice_no   text,
  reason       text,
  attachment_url text,
  total_amount bigint NOT NULL DEFAULT 0,
  created_by   bigint NOT NULL REFERENCES employees,
  approved_by  bigint REFERENCES employees,
  posted_at    timestamptz,
  due_on       date,
  created_at   timestamptz NOT NULL DEFAULT now(),
  CHECK ((kind IN ('RECEIPT', 'RETURN')) = (supplier_id IS NOT NULL)),
  CHECK ((status = 'POSTED') = (posted_at IS NOT NULL)),
  CHECK (kind NOT IN ('WASTE', 'ADJUSTMENT') OR btrim(coalesce(reason, '')) <> '')
);

CREATE TABLE stock_document_lines (
  id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  document_id      bigint NOT NULL REFERENCES stock_documents ON DELETE CASCADE,
  ingredient_id    bigint NOT NULL REFERENCES ingredients,
  purchase_unit_id bigint,
  quantity         numeric(14,3) NOT NULL DEFAULT 0, -- theo đơn vị nhập nếu có, ngược lại theo đơn vị kho
  unit_price       bigint CHECK (unit_price >= 0),
  line_amount      bigint GENERATED ALWAYS AS (round(quantity * unit_price)::bigint) STORED,
  lot_code         text,
  expires_on       date,
  system_quantity  numeric(14,3), -- tồn hệ thống lúc đếm
  actual_quantity  numeric(14,3) CHECK (actual_quantity >= 0),
  reason           text,
  FOREIGN KEY (purchase_unit_id, ingredient_id) REFERENCES purchase_units (id, ingredient_id)
);
CREATE INDEX ON stock_document_lines (document_id);

CREATE TABLE stock_movements (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  ingredient_id bigint NOT NULL REFERENCES ingredients,
  kind          text NOT NULL CHECK (kind IN ('RECEIPT', 'RETURN', 'COUNT', 'WASTE', 'ADJUSTMENT', 'SALE')),
  quantity      numeric(14,3) NOT NULL,
  value         bigint NOT NULL,
  order_item_id bigint REFERENCES order_items,
  document_line_id bigint REFERENCES stock_document_lines,
  created_by    bigint REFERENCES employees,
  created_at    timestamptz NOT NULL DEFAULT now(),
  CHECK ((kind = 'SALE') = (order_item_id IS NOT NULL)),
  CHECK (num_nonnulls(order_item_id, document_line_id) = 1)
);
CREATE INDEX ON stock_movements (ingredient_id, created_at);
CREATE INDEX ON stock_movements (order_item_id);
CREATE TRIGGER t_append_only BEFORE UPDATE OR DELETE ON stock_movements FOR EACH ROW EXECUTE FUNCTION forbid_change();

-- Ghi một biến động và cập nhật tồn. Trả về giá trị tuyệt đối của biến động.
CREATE FUNCTION apply_stock(p_ing bigint, p_kind text, p_qty numeric, p_value bigint, p_item bigint, p_line bigint)
RETURNS bigint LANGUAGE plpgsql AS $$
DECLARE g ingredients; v bigint; unit numeric;
BEGIN
  SELECT * INTO g FROM ingredients WHERE id = p_ing FOR UPDATE;
  unit := CASE WHEN g.on_hand > 0 AND g.stock_value > 0 THEN g.stock_value / g.on_hand ELSE g.last_unit_cost END;
  IF p_value IS NOT NULL THEN v := p_value;
  ELSIF p_qty < 0 AND g.on_hand > 0 AND -p_qty >= g.on_hand THEN
    v := -(g.stock_value + round((-p_qty - g.on_hand) * g.last_unit_cost)); -- xuất hết thì giá trị về 0
  ELSE v := round(p_qty * unit);
  END IF;
  INSERT INTO stock_movements (ingredient_id, kind, quantity, value, order_item_id, document_line_id, created_by)
  VALUES (p_ing, p_kind, p_qty, v, p_item, p_line, current_employee_id());
  UPDATE ingredients SET on_hand = on_hand + p_qty, stock_value = stock_value + v,
    last_unit_cost = CASE WHEN p_kind = 'RECEIPT' THEN round(v / p_qty, 4) ELSE last_unit_cost END
  WHERE id = p_ing;
  RETURN abs(v);
END $$;

-- Tồn và giá trị chỉ đổi qua biến động kho.
CREATE FUNCTION ingredients_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.on_hand <> 0 OR NEW.stock_value <> 0 THEN PERFORM fail('STOCK_DIRECT_EDIT', 'tồn đầu phải nhập bằng phiếu'); END IF;
  ELSIF pg_trigger_depth() = 1 AND (NEW.on_hand, NEW.stock_value) IS DISTINCT FROM (OLD.on_hand, OLD.stock_value) THEN
    PERFORM fail('STOCK_DIRECT_EDIT', 'tồn chỉ đổi qua phiếu kho và món bán');
  END IF;
  RETURN NEW;
END $$;
CREATE FUNCTION stock_movements_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF pg_trigger_depth() = 1 THEN PERFORM fail('STOCK_DIRECT_EDIT', 'biến động do hệ thống ghi'); END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT ON stock_movements FOR EACH ROW EXECUTE FUNCTION stock_movements_guard();
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE ON ingredients FOR EACH ROW EXECUTE FUNCTION ingredients_guard();

CREATE FUNCTION stock_lines_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE d stock_documents; did bigint := CASE WHEN TG_OP = 'DELETE' THEN OLD.document_id ELSE NEW.document_id END;
BEGIN
  IF TG_OP = 'UPDATE' AND NEW.document_id <> OLD.document_id THEN PERFORM fail('STOCK_DOC_LOCKED', 'không chuyển dòng sang phiếu khác'); END IF;
  SELECT * INTO d FROM stock_documents WHERE id = did FOR SHARE;
  IF d.status IN ('POSTED', 'CANCELLED') THEN PERFORM fail('STOCK_DOC_LOCKED', d.code || ' đã chốt'); END IF;
  IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
  IF d.kind = 'COUNT' THEN
    IF NEW.actual_quantity IS NULL THEN PERFORM fail('STOCK_LINE_INVALID', 'thiếu số thực tế'); END IF;
    IF TG_OP = 'INSERT' THEN SELECT on_hand INTO NEW.system_quantity FROM ingredients WHERE id = NEW.ingredient_id;
    ELSE NEW.system_quantity := OLD.system_quantity; END IF;
  ELSIF d.kind = 'ADJUSTMENT' THEN
    IF NEW.quantity = 0 THEN PERFORM fail('STOCK_LINE_INVALID', 'số lượng phải khác 0'); END IF;
  ELSE
    IF NEW.quantity <= 0 THEN PERFORM fail('STOCK_LINE_INVALID', 'số lượng phải lớn hơn 0'); END IF;
    IF d.kind IN ('RECEIPT', 'RETURN') AND NEW.unit_price IS NULL THEN PERFORM fail('STOCK_LINE_INVALID', 'thiếu đơn giá'); END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE OR DELETE ON stock_document_lines FOR EACH ROW EXECUTE FUNCTION stock_lines_guard();

CREATE FUNCTION stock_documents_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE l record; f numeric; amt bigint := 0; n int := 0;
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.status <> 'DRAFT' THEN PERFORM fail('STOCK_DOC_LOCKED', OLD.code || ' không được xóa'); END IF;
    RETURN OLD;
  END IF;
  IF TG_OP = 'INSERT' THEN
    IF NEW.status <> 'DRAFT' THEN PERFORM fail('STOCK_DOC_LOCKED', 'phiếu mới phải là nháp'); END IF;
    RETURN NEW;
  END IF;
  IF OLD.status IN ('POSTED', 'CANCELLED') THEN PERFORM fail('STOCK_DOC_LOCKED', OLD.code || ' đã chốt'); END IF;
  IF NEW.kind <> OLD.kind THEN PERFORM fail('STOCK_DOC_LOCKED', 'không đổi loại phiếu'); END IF;
  IF NEW.status = 'POSTED' THEN
    IF NEW.kind <> 'RECEIPT' THEN PERFORM require_permission(NEW.approved_by, 'STOCK_APPROVE'); END IF;
    NEW.posted_at := now();
    FOR l IN SELECT x.*, coalesce(u.factor, 1) AS factor FROM stock_document_lines x
             LEFT JOIN purchase_units u ON u.id = x.purchase_unit_id
             WHERE x.document_id = NEW.id ORDER BY x.ingredient_id, x.id LOOP
      n := n + 1; f := l.quantity * l.factor;
      CASE NEW.kind
        WHEN 'RECEIPT' THEN amt := amt + apply_stock(l.ingredient_id, 'RECEIPT', f, l.line_amount, NULL, l.id);
        WHEN 'RETURN' THEN amt := amt + apply_stock(l.ingredient_id, 'RETURN', -f, -l.line_amount, NULL, l.id);
        WHEN 'WASTE' THEN amt := amt + apply_stock(l.ingredient_id, 'WASTE', -f, NULL, NULL, l.id);
        WHEN 'ADJUSTMENT' THEN amt := amt + apply_stock(l.ingredient_id, 'ADJUSTMENT', f, NULL, NULL, l.id);
        WHEN 'COUNT' THEN
          IF l.actual_quantity <> l.system_quantity THEN
            IF btrim(coalesce(l.reason, '')) = '' THEN PERFORM fail('STOCK_LINE_INVALID', 'lệch phải ghi nguyên nhân'); END IF;
            amt := amt + apply_stock(l.ingredient_id, 'COUNT', l.actual_quantity - l.system_quantity, NULL, NULL, l.id);
          END IF;
      END CASE;
    END LOOP;
    IF n = 0 THEN PERFORM fail('STOCK_DOC_EMPTY', 'phiếu chưa có dòng'); END IF;
    NEW.total_amount := amt;
    IF NEW.kind = 'RECEIPT' AND NEW.due_on IS NULL THEN
      SELECT business_date() + payment_term_days INTO NEW.due_on FROM suppliers WHERE id = NEW.supplier_id;
    END IF;
  ELSE
    NEW.total_amount := OLD.total_amount;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE OR DELETE ON stock_documents FOR EACH ROW EXECUTE FUNCTION stock_documents_guard();

-- Trừ nguyên liệu cho một dòng món, đúng một lần.
CREATE FUNCTION deduct_order_item(p_item bigint) RETURNS bigint LANGUAGE plpgsql AS $$
DECLARE r record; total bigint := 0;
BEGIN
  FOR r IN
    SELECT q.ingredient_id, sum(q.qty) AS qty FROM (
      SELECT ri.ingredient_id,
             i.quantity * ri.quantity * coalesce((
               SELECT min(s.percent) FROM order_item_options o JOIN option_scales s ON s.option_value_id = o.option_value_id
               WHERE o.order_item_id = i.id AND s.ingredient_id = ri.ingredient_id), 100) / 100 AS qty
      FROM order_items i JOIN orders od ON od.id = i.order_id
      JOIN recipe_items ri ON ri.variant_id = i.variant_id AND ri.applies_to IN ('ALL', od.channel)
      WHERE i.id = p_item
      UNION ALL
      SELECT ori.ingredient_id, i.quantity * ori.quantity
      FROM order_items i JOIN order_item_options o ON o.order_item_id = i.id
      JOIN option_recipe_items ori ON ori.option_value_id = o.option_value_id
      WHERE i.id = p_item) q
    GROUP BY q.ingredient_id HAVING sum(q.qty) > 0 ORDER BY q.ingredient_id
  LOOP
    total := total + apply_stock(r.ingredient_id, 'SALE', -r.qty, NULL, p_item, NULL);
  END LOOP;
  RETURN total;
END $$;
