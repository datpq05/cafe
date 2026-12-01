-- Thực đơn: danh mục, món, size, tùy chọn và topping.
CREATE TABLE categories (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name          text NOT NULL UNIQUE,
  description   text,
  image_url     text,
  display_order int NOT NULL DEFAULT 0,
  is_active     boolean NOT NULL DEFAULT true
);

CREATE TABLE products (
  id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  category_id    bigint NOT NULL REFERENCES categories,
  sku            text NOT NULL UNIQUE,
  name           text NOT NULL CHECK (btrim(name) <> ''),
  description    text,
  image_url      text,
  calories       int CHECK (calories >= 0),
  badge          text CHECK (badge IN ('BEST', 'NEW', 'POPULAR')),
  station        text NOT NULL DEFAULT 'BAR' CHECK (station IN ('BAR', 'BAKERY')),
  status         text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SOLD_OUT', 'INACTIVE')),
  sell_dine_in   boolean NOT NULL DEFAULT true,
  sell_takeaway  boolean NOT NULL DEFAULT true,
  auto_sold_out  boolean NOT NULL DEFAULT true, -- báo hết khi thiếu nguyên liệu
  available_from time,
  available_to   time,
  created_at     timestamptz NOT NULL DEFAULT now(),
  updated_at     timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON products (category_id);
CREATE TRIGGER t_touch BEFORE UPDATE ON products FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

CREATE TABLE product_variants (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  product_id bigint NOT NULL REFERENCES products,
  name       text NOT NULL, -- S, M, L hoặc Mặc định
  price      bigint NOT NULL CHECK (price >= 0),
  is_active  boolean NOT NULL DEFAULT true,
  UNIQUE (product_id, name)
);

CREATE TABLE option_groups (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name        text NOT NULL UNIQUE,
  kind        text NOT NULL CHECK (kind IN ('SUGAR', 'ICE', 'TEMPERATURE', 'TOPPING', 'OTHER')),
  min_select  int NOT NULL DEFAULT 0 CHECK (min_select >= 0),
  max_select  int NOT NULL DEFAULT 1 CHECK (max_select >= 1),
  CHECK (max_select >= min_select)
);

CREATE TABLE option_values (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  group_id      bigint NOT NULL REFERENCES option_groups,
  name          text NOT NULL,
  price         bigint NOT NULL DEFAULT 0 CHECK (price >= 0),
  is_default    boolean NOT NULL DEFAULT false,
  is_available  boolean NOT NULL DEFAULT true,
  display_order int NOT NULL DEFAULT 0,
  UNIQUE (group_id, name)
);

CREATE TABLE product_option_groups (
  product_id bigint NOT NULL REFERENCES products ON DELETE CASCADE,
  group_id   bigint NOT NULL REFERENCES option_groups,
  PRIMARY KEY (product_id, group_id)
);

-- Món đã từng bán bị khóa ngoại giữ lại; báo lỗi rõ ràng và luôn yêu cầu ngừng bán thay vì xóa.
CREATE FUNCTION products_no_delete() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  IF EXISTS (SELECT 1 FROM order_items i JOIN product_variants v ON v.id = i.variant_id WHERE v.product_id = OLD.id) THEN
    PERFORM fail('PRODUCT_HAS_ORDERS', 'món đã có đơn, hãy chuyển sang ngừng bán');
  END IF;
  RETURN OLD;
END $$;
CREATE TRIGGER t_no_delete BEFORE DELETE ON products FOR EACH ROW EXECUTE FUNCTION products_no_delete();
