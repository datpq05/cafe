-- Mở rộng cổng thanh toán hỗ trợ MoMo song song với VNPAY, mỗi đơn tối đa 1 giao dịch cổng đang chờ.
ALTER TABLE payments DROP CONSTRAINT IF EXISTS payments_provider_check;
ALTER TABLE payments ADD CONSTRAINT payments_provider_check CHECK (provider IN ('VNPAY', 'MOMO'));

ALTER TABLE payment_gateway_events DROP CONSTRAINT IF EXISTS payment_gateway_events_provider_check;
ALTER TABLE payment_gateway_events ADD CONSTRAINT payment_gateway_events_provider_check CHECK (provider IN ('VNPAY', 'MOMO'));

CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_one_pending_gateway_per_order
  ON payments (order_id)
  WHERE provider IS NOT NULL AND status = 'PENDING';

GRANT SELECT, INSERT ON payment_gateway_events TO cafe_app;
