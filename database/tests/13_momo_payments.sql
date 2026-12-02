\o /dev/null
BEGIN;
DO $$
DECLARE o bigint; p bigint; p2 bigint;
BEGIN
  PERFORM set_config('app.employee_id', t_emp('NV09')::text, true);
  o := t_order('TAKEAWAY'); PERFORM t_item(o, 'CF03', 'M');

  -- Cho phép tạo giao dịch chờ qua MOMO và chặn tạo cùng lúc giao dịch cổng chờ thứ hai trên cùng đơn
  INSERT INTO payments (order_id, method, amount, provider, provider_txn_ref)
    VALUES (o, 'BANK_QR', 20000, 'MOMO', 'MOMO-T1') RETURNING id INTO p;

  PERFORM t_rejects('chỉ một giao dịch cổng chờ tại một thời điểm (cùng cổng)',
    format($q$INSERT INTO payments (order_id, method, amount, provider, provider_txn_ref) VALUES (%s, 'BANK_QR', 35000, 'MOMO', 'MOMO-T2')$q$, o),
    'uq_payments_one_pending_gateway_per_order');
  PERFORM t_rejects('chỉ một giao dịch cổng chờ tại một thời điểm (khác cổng)',
    format($q$INSERT INTO payments (order_id, method, amount, provider, provider_txn_ref) VALUES (%s, 'BANK_QR', 35000, 'VNPAY', 'VNP-T2')$q$, o),
    'uq_payments_one_pending_gateway_per_order');

  -- Sau khi giao dịch cũ FAILED, có thể chuyển sang cổng khác
  UPDATE payments SET status = 'FAILED' WHERE id = p;
  INSERT INTO payments (order_id, method, amount, provider, provider_txn_ref)
    VALUES (o, 'BANK_QR', 35000, 'VNPAY', 'VNP-T3') RETURNING id INTO p2;
  UPDATE payments SET status = 'FAILED' WHERE id = p2;

  -- Thành công đến muộn cho giao dịch MOMO vẫn áp dụng qua trigger payments_guard
  INSERT INTO payments (order_id, method, amount, provider, provider_txn_ref)
    VALUES (o, 'BANK_QR', 55000, 'MOMO', 'MOMO-LATE') RETURNING id INTO p;
  UPDATE payments SET status = 'FAILED' WHERE id = p;
  UPDATE payments SET status = 'PAID', external_ref = '900123456' WHERE id = p;
  PERFORM t_eq('ghi nhận muộn MOMO', (SELECT payment_status FROM orders WHERE id = o), 'PAID');
  PERFORM t_ok('có thời điểm trả MOMO', (SELECT paid_at IS NOT NULL FROM payments WHERE id = p));

  -- payment_gateway_events nhận MOMO và từ chối cổng không hợp lệ
  INSERT INTO payment_gateway_events (provider, kind, txn_ref, payment_id, signature_valid, response_code, outcome, payload)
    VALUES ('MOMO', 'IPN', 'MOMO-T1', p, true, '0', 'APPLIED', '{"resultCode":0}');
  PERFORM t_rejects('từ chối cổng lạ',
    format($q$INSERT INTO payment_gateway_events (provider, kind, txn_ref, payment_id, signature_valid, response_code, outcome, payload) VALUES ('ZALOPAY', 'IPN', 'Z1', %s, true, '0', 'REJECTED', '{}')$q$, p),
    'payment_gateway_events_provider_check');
END $$;
ROLLBACK;
