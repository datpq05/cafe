-- Giao dịch qua cổng thanh toán (VNPAY sandbox) và thông báo của cổng.
ALTER TABLE payments
  ADD COLUMN provider text CHECK (provider IN ('VNPAY')),
  ADD COLUMN provider_txn_ref text UNIQUE,   -- vnp_TxnRef, mã ta gửi cho cổng
  ADD CHECK ((provider IS NULL) = (provider_txn_ref IS NULL)),
  ADD CHECK (provider IS NULL OR method <> 'CASH');

CREATE TABLE payment_gateway_events (
  id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  provider        text NOT NULL CHECK (provider IN ('VNPAY')),
  kind            text NOT NULL CHECK (kind IN ('IPN', 'RETURN', 'QUERY', 'REFUND')),
  txn_ref         text,
  payment_id      bigint REFERENCES payments,
  signature_valid boolean NOT NULL,
  response_code   text,
  outcome         text NOT NULL CHECK (outcome IN ('APPLIED', 'DUPLICATE', 'REJECTED', 'NEEDS_REVIEW')),
  payload         jsonb NOT NULL,
  created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON payment_gateway_events (txn_ref);
CREATE INDEX ON payment_gateway_events (created_at) WHERE outcome = 'NEEDS_REVIEW';
CREATE TRIGGER t_append_only BEFORE UPDATE OR DELETE ON payment_gateway_events FOR EACH ROW EXECUTE FUNCTION forbid_change();
GRANT SELECT, INSERT ON payment_gateway_events TO cafe_app;

-- Như V7, thêm: giao dịch qua cổng được chuyển FAILED -> PAID khi thông báo thành công đến muộn,
-- miễn là đơn chưa hủy và chưa được thu đủ bằng cách khác. Trường hợp còn lại backend ghi NEEDS_REVIEW.
CREATE OR REPLACE FUNCTION payments_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE o orders; committed bigint; late boolean;
BEGIN
  IF TG_OP = 'DELETE' THEN PERFORM fail('PAYMENT_LOCKED', 'không xóa giao dịch'); END IF;
  IF TG_OP = 'INSERT' THEN
    SELECT * INTO o FROM orders WHERE id = NEW.order_id FOR UPDATE;
    IF o.status = 'CANCELLED' THEN PERFORM fail('ORDER_CANCELLED', 'không thu tiền đơn đã hủy'); END IF;
    IF NOT EXISTS (SELECT 1 FROM order_items WHERE order_id = o.id AND kitchen_status <> 'CANCELLED') THEN PERFORM fail('ORDER_EMPTY', 'đơn chưa có món'); END IF;
    IF NEW.status NOT IN ('PENDING', 'PAID') THEN PERFORM fail('PAYMENT_LOCKED', 'trạng thái ban đầu không hợp lệ'); END IF;
    IF NEW.provider IS NOT NULL AND NEW.status <> 'PENDING' THEN PERFORM fail('PAYMENT_LOCKED', 'giao dịch qua cổng phải bắt đầu ở trạng thái chờ'); END IF;
    SELECT coalesce(sum(amount), 0) INTO committed FROM payments WHERE order_id = o.id AND status IN ('PENDING', 'PAID', 'REFUNDED');
    IF committed + NEW.amount > o.total THEN PERFORM fail('PAYMENT_EXCEEDS_TOTAL', 'vượt số cần thu'); END IF;
    IF NEW.cash_shift_id IS NOT NULL THEN PERFORM require_open_shift(NEW.cash_shift_id); END IF;
    NEW.received_by := coalesce(NEW.received_by, current_employee_id());
  ELSE
    SELECT * INTO o FROM orders WHERE id = OLD.order_id FOR UPDATE;
    late := OLD.status = 'FAILED' AND NEW.status = 'PAID' AND OLD.provider IS NOT NULL;
    IF (NEW.order_id, NEW.method, NEW.amount, NEW.tendered, NEW.cash_shift_id, NEW.received_by, NEW.created_at, NEW.provider, NEW.provider_txn_ref)
       IS DISTINCT FROM (OLD.order_id, OLD.method, OLD.amount, OLD.tendered, OLD.cash_shift_id, OLD.received_by, OLD.created_at, OLD.provider, OLD.provider_txn_ref)
       OR (OLD.status <> 'PENDING' AND NOT late AND (NEW.external_ref, NEW.paid_at) IS DISTINCT FROM (OLD.external_ref, OLD.paid_at)) THEN
      PERFORM fail('PAYMENT_LOCKED', 'không sửa giao dịch');
    END IF;
    IF NEW.status <> OLD.status AND NOT (
         (OLD.status = 'PENDING' AND NEW.status IN ('PAID', 'FAILED')) OR late
         OR (OLD.status = 'PAID' AND NEW.status = 'REFUNDED' AND pg_trigger_depth() > 1)) THEN
      PERFORM fail('PAYMENT_INVALID_TRANSITION', OLD.status || ' -> ' || NEW.status);
    END IF;
    IF OLD.status IN ('PENDING', 'FAILED') AND NEW.status = 'PAID' THEN
      IF o.status = 'CANCELLED' THEN PERFORM fail('ORDER_CANCELLED', 'đơn đã hủy'); END IF;
      IF late THEN
        SELECT coalesce(sum(amount), 0) INTO committed FROM payments WHERE order_id = o.id AND status IN ('PENDING', 'PAID', 'REFUNDED');
        IF committed + NEW.amount > o.total THEN PERFORM fail('PAYMENT_EXCEEDS_TOTAL', 'đơn đã được thu bằng giao dịch khác'); END IF;
      END IF;
      IF NEW.cash_shift_id IS NOT NULL THEN PERFORM require_open_shift(NEW.cash_shift_id); END IF;
    END IF;
  END IF;
  IF NEW.status = 'PAID' AND NEW.paid_at IS NULL THEN NEW.paid_at := now(); END IF;
  RETURN NEW;
END $$;
