-- Bàn, ca két, đơn, thanh toán, hoàn tiền, điểm, hóa đơn điện tử.
CREATE TABLE areas (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name          text NOT NULL UNIQUE,
  display_order int NOT NULL DEFAULT 0
);

CREATE TABLE cafe_tables (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  area_id    bigint NOT NULL REFERENCES areas,
  code       text NOT NULL UNIQUE,
  seats      int NOT NULL CHECK (seats > 0),
  qr_token   uuid NOT NULL UNIQUE DEFAULT gen_random_uuid(),
  is_dirty   boolean NOT NULL DEFAULT false, -- chờ dọn
  is_active  boolean NOT NULL DEFAULT true
);

CREATE TABLE table_reservations (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  table_id      bigint NOT NULL REFERENCES cafe_tables,
  customer_id   bigint REFERENCES customers,
  guest_name    text NOT NULL,
  guest_phone   text,
  guests        int NOT NULL CHECK (guests > 0),
  starts_at     timestamptz NOT NULL,
  ends_at       timestamptz NOT NULL CHECK (ends_at > starts_at),
  status        text NOT NULL DEFAULT 'BOOKED' CHECK (status IN ('BOOKED', 'SEATED', 'NO_SHOW', 'CANCELLED')),
  created_by    bigint REFERENCES employees,
  created_at    timestamptz NOT NULL DEFAULT now(),
  EXCLUDE USING gist (table_id WITH =, tstzrange(starts_at, ends_at) WITH &&) WHERE (status IN ('BOOKED', 'SEATED'))
);

CREATE TABLE cash_shifts (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  register      text NOT NULL DEFAULT 'POS-1',
  status        text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED', 'APPROVED')),
  opened_by     bigint NOT NULL REFERENCES employees,
  opened_at     timestamptz NOT NULL DEFAULT now(),
  opening_cash  bigint NOT NULL CHECK (opening_cash >= 0),
  closed_by     bigint REFERENCES employees,
  closed_at     timestamptz,
  expected_cash bigint,
  counted_cash  bigint CHECK (counted_cash >= 0),
  difference    bigint GENERATED ALWAYS AS (counted_cash - expected_cash) STORED,
  reason        text,
  left_for_next bigint CHECK (left_for_next >= 0),
  handed_to     bigint REFERENCES employees,
  approved_by   bigint REFERENCES employees,
  approved_at   timestamptz,
  CHECK (status = 'OPEN' OR (closed_by IS NOT NULL AND closed_at IS NOT NULL AND counted_cash IS NOT NULL AND expected_cash IS NOT NULL)),
  CHECK ((status = 'APPROVED') = (approved_by IS NOT NULL))
);
CREATE UNIQUE INDEX cash_shifts_one_open ON cash_shifts (register) WHERE status = 'OPEN';

CREATE TABLE daily_counters (
  business_date date NOT NULL,
  name          text NOT NULL,
  value         int NOT NULL,
  PRIMARY KEY (business_date, name)
);

CREATE SEQUENCE order_code_seq START 1001;

CREATE TABLE orders (
  id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code             text NOT NULL UNIQUE DEFAULT 'A' || nextval('order_code_seq'),
  business_date    date NOT NULL DEFAULT business_date(),
  channel          text NOT NULL CHECK (channel IN ('DINE_IN', 'TAKEAWAY')),
  source           text NOT NULL DEFAULT 'POS' CHECK (source IN ('POS', 'WEB', 'QR')),
  table_id         bigint REFERENCES cafe_tables,
  queue_number     int,
  parent_order_id  bigint REFERENCES orders, -- đơn gốc khi tách
  customer_id      bigint REFERENCES customers,
  guest_name       text,
  guest_phone      text,
  guests           int CHECK (guests > 0),
  pickup_at        timestamptz,
  note             text,
  status           text NOT NULL DEFAULT 'PENDING'
                   CHECK (status IN ('PENDING', 'CONFIRMED', 'PREPARING', 'READY', 'COMPLETED', 'CANCELLED')),
  payment_status   text NOT NULL DEFAULT 'UNPAID'
                   CHECK (payment_status IN ('UNPAID', 'PENDING', 'PAID', 'FAILED', 'REFUNDED')),
  subtotal         bigint NOT NULL DEFAULT 0 CHECK (subtotal >= 0),
  discount_amount  bigint NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
  points_used      bigint NOT NULL DEFAULT 0 CHECK (points_used >= 0),
  points_discount  bigint NOT NULL DEFAULT 0 CHECK (points_discount >= 0),
  total            bigint GENERATED ALWAYS AS (subtotal - discount_amount - points_discount) STORED,
  tax_rate_percent numeric(5,2) CHECK (tax_rate_percent >= 0), -- giá đã gồm thuế, chờ TAX_RULES
  cancel_reason      text,
  cancel_approved_by bigint REFERENCES employees,
  created_by       bigint REFERENCES employees,
  created_at       timestamptz NOT NULL DEFAULT now(),
  updated_at       timestamptz NOT NULL DEFAULT now(),
  completed_at     timestamptz,
  CONSTRAINT order_table_rule CHECK ((channel = 'DINE_IN') = (table_id IS NOT NULL)),
  CONSTRAINT order_queue_rule CHECK ((channel = 'TAKEAWAY') = (queue_number IS NOT NULL)),
  CONSTRAINT order_discount_limit CHECK (discount_amount + points_discount <= subtotal),
  CONSTRAINT order_cancel_reason CHECK (status <> 'CANCELLED' OR btrim(coalesce(cancel_reason, '')) <> ''),
  UNIQUE (business_date, queue_number)
);
CREATE INDEX ON orders (business_date);
CREATE INDEX ON orders (customer_id, created_at DESC);
CREATE INDEX orders_open ON orders (status) WHERE status NOT IN ('COMPLETED', 'CANCELLED');
CREATE INDEX orders_open_table ON orders (table_id) WHERE status NOT IN ('COMPLETED', 'CANCELLED');

CREATE TABLE order_items (
  id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  order_id       bigint NOT NULL REFERENCES orders,
  variant_id     bigint NOT NULL REFERENCES product_variants,
  product_name   text NOT NULL,
  variant_name   text NOT NULL,
  station        text NOT NULL,
  quantity       int NOT NULL CHECK (quantity > 0),
  base_price     bigint NOT NULL CHECK (base_price >= 0),
  options_price  bigint NOT NULL DEFAULT 0 CHECK (options_price >= 0),
  line_total     bigint GENERATED ALWAYS AS (quantity * (base_price + options_price)) STORED,
  cost_amount    bigint, -- giá vốn cả dòng, ghi khi trừ kho
  kitchen_status text NOT NULL DEFAULT 'QUEUED' CHECK (kitchen_status IN ('QUEUED', 'PREPARING', 'READY', 'SERVED', 'CANCELLED')),
  deducted_at    timestamptz,
  note           text,
  created_at     timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON order_items (order_id);
CREATE INDEX ON order_items (variant_id);

CREATE TABLE order_item_options (
  id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  order_item_id   bigint NOT NULL REFERENCES order_items ON DELETE CASCADE,
  option_value_id bigint NOT NULL REFERENCES option_values,
  name            text NOT NULL,
  price           bigint NOT NULL CHECK (price >= 0),
  UNIQUE (order_item_id, option_value_id)
);

CREATE TABLE order_discounts (
  id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  order_id     bigint NOT NULL REFERENCES orders,
  kind         text NOT NULL CHECK (kind IN ('PROMOTION', 'TIER', 'REWARD', 'MANUAL')),
  promotion_id bigint REFERENCES promotions,
  amount       bigint NOT NULL DEFAULT 0 CHECK (amount >= 0),
  reason       text,
  approved_by  bigint REFERENCES employees,
  created_at   timestamptz NOT NULL DEFAULT now(),
  CHECK ((kind = 'PROMOTION') = (promotion_id IS NOT NULL)),
  CHECK (kind <> 'MANUAL' OR (approved_by IS NOT NULL AND btrim(coalesce(reason, '')) <> '')),
  UNIQUE (order_id, promotion_id)
);
CREATE UNIQUE INDEX ON order_discounts (order_id) WHERE kind = 'TIER';

CREATE TABLE order_status_history (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  order_id   bigint NOT NULL REFERENCES orders,
  old_status text,
  new_status text NOT NULL,
  changed_by bigint REFERENCES employees,
  changed_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON order_status_history (order_id);

CREATE TABLE order_table_moves (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  order_id      bigint NOT NULL REFERENCES orders,
  from_table_id bigint NOT NULL REFERENCES cafe_tables,
  to_table_id   bigint NOT NULL REFERENCES cafe_tables,
  moved_by      bigint REFERENCES employees,
  moved_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE payments (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  order_id      bigint NOT NULL REFERENCES orders,
  method        text NOT NULL CHECK (method IN ('CASH', 'BANK_QR', 'CARD', 'EWALLET')),
  amount        bigint NOT NULL CHECK (amount > 0),
  tendered      bigint,
  change_due    bigint GENERATED ALWAYS AS (tendered - amount) STORED,
  status        text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'REFUNDED')),
  cash_shift_id bigint REFERENCES cash_shifts,
  external_ref  text UNIQUE, -- mã giao dịch, chặn ghi trùng khi cổng thanh toán gọi lại
  expires_at    timestamptz,
  paid_at       timestamptz,
  received_by   bigint REFERENCES employees,
  created_at    timestamptz NOT NULL DEFAULT now(),
  CHECK (method <> 'CASH' OR (cash_shift_id IS NOT NULL AND tendered >= amount AND tendered IS NOT NULL)),
  CHECK (method = 'CASH' OR tendered IS NULL),
  CHECK ((status IN ('PAID', 'REFUNDED')) = (paid_at IS NOT NULL))
);
CREATE INDEX ON payments (order_id);
CREATE INDEX ON payments (cash_shift_id);

CREATE TABLE payment_refunds (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  payment_id    bigint NOT NULL REFERENCES payments,
  order_item_id bigint REFERENCES order_items,
  method        text NOT NULL CHECK (method IN ('CASH', 'BANK_QR', 'CARD', 'EWALLET')),
  amount        bigint NOT NULL CHECK (amount > 0),
  reason        text NOT NULL CHECK (btrim(reason) <> ''),
  cash_shift_id bigint REFERENCES cash_shifts,
  approved_by   bigint NOT NULL REFERENCES employees,
  created_by    bigint REFERENCES employees,
  created_at    timestamptz NOT NULL DEFAULT now(),
  CHECK ((method = 'CASH') = (cash_shift_id IS NOT NULL))
);
CREATE INDEX ON payment_refunds (payment_id);

CREATE TABLE points_ledger (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  customer_id bigint NOT NULL REFERENCES customers,
  order_id    bigint REFERENCES orders,
  kind        text NOT NULL CHECK (kind IN ('EARN', 'REDEEM_ORDER', 'REDEEM_REWARD', 'ADJUST', 'REVERSE')),
  points      bigint NOT NULL CHECK (points <> 0),
  reason      text,
  created_by  bigint REFERENCES employees,
  created_at  timestamptz NOT NULL DEFAULT now(),
  CHECK (kind <> 'EARN' OR (points > 0 AND order_id IS NOT NULL)),
  CHECK (kind NOT IN ('REDEEM_ORDER', 'REDEEM_REWARD') OR points < 0),
  CHECK (kind <> 'REDEEM_ORDER' OR order_id IS NOT NULL),
  CHECK (kind <> 'ADJUST' OR (created_by IS NOT NULL AND btrim(coalesce(reason, '')) <> ''))
);
CREATE INDEX ON points_ledger (customer_id, created_at DESC);
CREATE UNIQUE INDEX ON points_ledger (order_id) WHERE kind = 'EARN';
CREATE UNIQUE INDEX ON points_ledger (order_id) WHERE kind = 'REDEEM_ORDER';

CREATE TABLE reward_redemptions (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  reward_id   bigint NOT NULL REFERENCES rewards,
  customer_id bigint NOT NULL REFERENCES customers,
  code        uuid NOT NULL UNIQUE DEFAULT gen_random_uuid(),
  expires_at  timestamptz NOT NULL,
  used_order_id bigint REFERENCES orders,
  used_at     timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now(),
  CHECK ((used_order_id IS NULL) = (used_at IS NULL))
);

ALTER TABLE order_discounts ADD COLUMN redemption_id bigint REFERENCES reward_redemptions,
  ADD CHECK ((kind = 'REWARD') = (redemption_id IS NOT NULL));

CREATE TABLE product_reviews (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  product_id  bigint NOT NULL REFERENCES products,
  customer_id bigint NOT NULL REFERENCES customers,
  order_id    bigint NOT NULL REFERENCES orders,
  rating      int NOT NULL CHECK (rating BETWEEN 1 AND 5),
  comment     text,
  created_at  timestamptz NOT NULL DEFAULT now(),
  UNIQUE (product_id, customer_id, order_id)
);

CREATE TABLE einvoices (
  id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  order_id       bigint NOT NULL REFERENCES orders,
  adjusts_id     bigint REFERENCES einvoices, -- hóa đơn bị điều chỉnh
  status         text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ISSUED', 'ERROR', 'ADJUSTED')),
  invoice_number text UNIQUE,
  tax_authority_code text,
  buyer_name     text,
  buyer_tax_code text,
  buyer_email    text,
  amount         bigint NOT NULL CHECK (amount >= 0),
  error_message  text,
  issued_at      timestamptz,
  created_at     timestamptz NOT NULL DEFAULT now(),
  CHECK (status NOT IN ('ISSUED', 'ADJUSTED') OR (invoice_number IS NOT NULL AND issued_at IS NOT NULL)),
  CHECK (status <> 'ERROR' OR error_message IS NOT NULL)
);
CREATE UNIQUE INDEX ON einvoices (order_id) WHERE adjusts_id IS NULL;
