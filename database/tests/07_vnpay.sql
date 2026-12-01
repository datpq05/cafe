\o /dev/null
BEGIN;
DO $$
DECLARE o bigint; p bigint; p2 bigint;
BEGIN
  PERFORM set_config('app.employee_id', t_emp('NV09')::text, true);
  o := t_order('TAKEAWAY'); PERFORM t_item(o, 'CF03', 'M');
  PERFORM t_rejects('qua cổng không được tự đặt đã trả', format($q$INSERT INTO payments (order_id, method, amount, status, provider, provider_txn_ref) VALUES (%s, 'BANK_QR', 55000, 'PAID', 'VNPAY', 'T0')$q$, o), 'PAYMENT_LOCKED');
  PERFORM t_rejects('thiếu mã gửi cổng', format($q$INSERT INTO payments (order_id, method, amount, provider) VALUES (%s, 'BANK_QR', 55000, 'VNPAY')$q$, o), 'check constraint');
  INSERT INTO payments (order_id, method, amount, provider, provider_txn_ref) VALUES (o, 'BANK_QR', 55000, 'VNPAY', 'T1') RETURNING id INTO p;
  PERFORM t_rejects('đổi mã gửi cổng', format($q$UPDATE payments SET provider_txn_ref = 'T9' WHERE id = %s$q$, p), 'PAYMENT_LOCKED');
  UPDATE payments SET status = 'FAILED' WHERE id = p;
  PERFORM t_eq('thất bại', (SELECT payment_status FROM orders WHERE id = o), 'FAILED');
  -- Thành công đến muộn
  UPDATE payments SET status = 'PAID', external_ref = 'VNP-1' WHERE id = p;
  PERFORM t_eq('ghi nhận muộn', (SELECT payment_status FROM orders WHERE id = o), 'PAID');
  PERFORM t_ok('có thời điểm trả', (SELECT paid_at IS NOT NULL FROM payments WHERE id = p));
  -- Đến muộn nhưng đã thu cách khác
  o := t_order('TAKEAWAY'); PERFORM t_item(o, 'CF03', 'M');
  INSERT INTO payments (order_id, method, amount, provider, provider_txn_ref) VALUES (o, 'BANK_QR', 55000, 'VNPAY', 'T2') RETURNING id INTO p;
  UPDATE payments SET status = 'FAILED' WHERE id = p; PERFORM t_pay(o);
  PERFORM t_rejects('thu hai lần', format($q$UPDATE payments SET status = 'PAID' WHERE id = %s$q$, p), 'PAYMENT_EXCEEDS_TOTAL');
  -- Đến muộn nhưng đơn đã hủy
  o := t_order('TAKEAWAY'); PERFORM t_item(o, 'CF03', 'M');
  INSERT INTO payments (order_id, method, amount, provider, provider_txn_ref) VALUES (o, 'BANK_QR', 55000, 'VNPAY', 'T3') RETURNING id INTO p;
  UPDATE payments SET status = 'FAILED' WHERE id = p;
  UPDATE orders SET status = 'CANCELLED', cancel_reason = 'x' WHERE id = o;
  PERFORM t_rejects('đơn đã hủy', format($q$UPDATE payments SET status = 'PAID' WHERE id = %s$q$, p), 'ORDER_CANCELLED');
  -- Giao dịch thường không được hồi sinh
  o := t_order('TAKEAWAY'); PERFORM t_item(o, 'CF03', 'M');
  INSERT INTO payments (order_id, method, amount) VALUES (o, 'CARD', 55000) RETURNING id INTO p2;
  UPDATE payments SET status = 'FAILED' WHERE id = p2;
  PERFORM t_rejects('thẻ thường thất bại rồi thành công', format($q$UPDATE payments SET status = 'PAID' WHERE id = %s$q$, p2), 'PAYMENT_INVALID_TRANSITION');
  INSERT INTO payment_gateway_events (provider, kind, txn_ref, payment_id, signature_valid, response_code, outcome, payload) VALUES ('VNPAY', 'IPN', 'T3', p, true, '00', 'NEEDS_REVIEW', '{}');
  PERFORM t_rejects('sửa thông báo cổng', 'UPDATE payment_gateway_events SET outcome = ''APPLIED''', 'APPEND_ONLY');
END $$;
ROLLBACK;
