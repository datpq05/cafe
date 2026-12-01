-- Khách hàng, hạng, khuyến mãi. Sổ điểm nằm ở V4 vì gắn với đơn.
CREATE TABLE membership_tiers (
  id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code             text NOT NULL UNIQUE,
  name             text NOT NULL,
  min_spent        bigint NOT NULL UNIQUE CHECK (min_spent >= 0),
  discount_percent int NOT NULL DEFAULT 0 CHECK (discount_percent BETWEEN 0 AND 100)
);
INSERT INTO membership_tiers (code, name, min_spent, discount_percent) VALUES
  ('BRONZE', 'Đồng', 0, 0), ('SILVER', 'Bạc', 500000, 0),
  ('GOLD', 'Vàng', 2500000, 5), ('PLATINUM', 'Bạch kim', 5000000, 5);

CREATE TABLE customers (
  id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  full_name      text NOT NULL,
  phone          text UNIQUE,
  email          text UNIQUE,
  password_hash  text,
  google_subject text UNIQUE,
  avatar_url     text,
  birthday       date,
  address        text,
  tax_code       text,
  company_name   text,
  points_balance bigint NOT NULL DEFAULT 0 CHECK (points_balance >= 0),
  total_spent    bigint NOT NULL DEFAULT 0 CHECK (total_spent >= 0),
  is_active      boolean NOT NULL DEFAULT true,
  created_at     timestamptz NOT NULL DEFAULT now(),
  updated_at     timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER t_touch BEFORE UPDATE ON customers FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

CREATE FUNCTION customer_tier(p_spent bigint) RETURNS membership_tiers
LANGUAGE sql STABLE AS $$
  SELECT t FROM membership_tiers t WHERE t.min_spent <= p_spent ORDER BY t.min_spent DESC LIMIT 1
$$;

CREATE TABLE otp_codes (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  phone       text NOT NULL,
  code_hash   text NOT NULL,
  purpose     text NOT NULL CHECK (purpose IN ('LOGIN', 'REGISTER', 'RESET_PASSWORD')),
  attempts    int NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 5),
  expires_at  timestamptz NOT NULL,
  consumed_at timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON otp_codes (phone, created_at DESC);

CREATE TABLE customer_favorites (
  customer_id bigint NOT NULL REFERENCES customers ON DELETE CASCADE,
  product_id  bigint NOT NULL REFERENCES products ON DELETE CASCADE,
  created_at  timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (customer_id, product_id)
);

CREATE TABLE notifications (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  customer_id bigint NOT NULL REFERENCES customers ON DELETE CASCADE,
  kind        text NOT NULL CHECK (kind IN ('ORDER', 'PAYMENT', 'PROMOTION', 'LOYALTY', 'VOUCHER')),
  title       text NOT NULL,
  body        text NOT NULL,
  link        text,
  read_at     timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON notifications (customer_id, created_at DESC);

CREATE TABLE promotions (
  id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code               text UNIQUE, -- trống: tự áp dụng
  name               text NOT NULL,
  kind               text NOT NULL CHECK (kind IN ('PERCENT', 'FIXED', 'BUY_X_GET_Y', 'FREE_TOPPING', 'FREE_DRINK', 'COMBO')),
  value              bigint CHECK (value > 0),
  rule               jsonb NOT NULL DEFAULT '{}', -- tham số cho BUY_X_GET_Y, COMBO
  max_discount       bigint CHECK (max_discount > 0),
  min_order          bigint NOT NULL DEFAULT 0 CHECK (min_order >= 0),
  min_tier_id        bigint REFERENCES membership_tiers,
  for_dine_in        boolean NOT NULL DEFAULT true,
  for_takeaway       boolean NOT NULL DEFAULT true,
  stackable          boolean NOT NULL DEFAULT false, -- dùng chung được với ưu đãi khác
  starts_at          timestamptz NOT NULL,
  ends_at            timestamptz NOT NULL,
  weekdays           int[] CHECK (weekdays <@ ARRAY[1,2,3,4,5,6,7]), -- 1 là thứ Hai
  time_from          time,
  time_to            time,
  usage_limit        int CHECK (usage_limit > 0),
  per_customer_limit int CHECK (per_customer_limit > 0),
  used_count         int NOT NULL DEFAULT 0 CHECK (used_count >= 0),
  is_active          boolean NOT NULL DEFAULT true,
  created_at         timestamptz NOT NULL DEFAULT now(),
  updated_at         timestamptz NOT NULL DEFAULT now(),
  CHECK (ends_at > starts_at),
  CHECK (kind <> 'PERCENT' OR value BETWEEN 1 AND 100),
  CHECK (kind NOT IN ('PERCENT', 'FIXED') OR value IS NOT NULL),
  CHECK (usage_limit IS NULL OR used_count <= usage_limit),
  CHECK ((time_from IS NULL) = (time_to IS NULL))
);
CREATE TRIGGER t_touch BEFORE UPDATE ON promotions FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

CREATE TABLE promotion_products (
  promotion_id bigint NOT NULL REFERENCES promotions ON DELETE CASCADE,
  product_id   bigint NOT NULL REFERENCES products,
  PRIMARY KEY (promotion_id, product_id)
);

CREATE TABLE promotion_categories (
  promotion_id bigint NOT NULL REFERENCES promotions ON DELETE CASCADE,
  category_id  bigint NOT NULL REFERENCES categories,
  PRIMARY KEY (promotion_id, category_id)
);

CREATE TABLE rewards (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name        text NOT NULL,
  kind        text NOT NULL CHECK (kind IN ('VOUCHER', 'DISCOUNT', 'FREE_DRINK', 'FREE_TOPPING')),
  points_cost bigint NOT NULL CHECK (points_cost > 0),
  value       bigint CHECK (value > 0),
  valid_days  int NOT NULL DEFAULT 30 CHECK (valid_days > 0),
  is_active   boolean NOT NULL DEFAULT true
);
