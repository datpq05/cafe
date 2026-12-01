\o /dev/null
BEGIN;
DO $$
DECLARE o bigint; o2 bigint; i bigint; p bigint; r record;
BEGIN
  PERFORM set_config('app.employee_id', t_emp('NV09')::text, true);
  -- Kênh bán và bàn
  PERFORM t_rejects('tại chỗ thiếu bàn', $q$INSERT INTO orders (channel) VALUES ('DINE_IN')$q$, 'order_table_rule');
  PERFORM t_rejects('mang đi có bàn', $q$INSERT INTO orders (channel, table_id) SELECT 'TAKEAWAY', min(id) FROM cafe_tables$q$, 'order_table_rule');
  o := t_order('TAKEAWAY');
  PERFORM t_ok('mang đi có số gọi', (SELECT queue_number > 0 FROM orders WHERE id = o));
  PERFORM t_rejects('đơn mới không được tự đặt đã trả', $q$INSERT INTO orders (channel, payment_status) VALUES ('TAKEAWAY', 'PAID')$q$, 'ORDER_INVALID');

  -- Giá, tùy chọn, tổng
  o := t_order('DINE_IN');
  PERFORM t_rejects('thu tiền đơn rỗng', format($q$INSERT INTO payments (order_id, method, amount, status) VALUES (%s, 'CARD', 1, 'PAID')$q$, o), 'ORDER_EMPTY');
  PERFORM t_rejects('xác nhận đơn rỗng', format($q$UPDATE orders SET status = 'CONFIRMED' WHERE id = %s$q$, o), 'ORDER_EMPTY');
  PERFORM t_rejects('món tạm hết', format($q$SELECT t_item(%s, 'BA03', 'Mặc định')$q$, o), 'PRODUCT_UNAVAILABLE');
  i := t_item(o, 'CF03', 'M', 2);
  PERFORM t_eq('tổng 2 latte', (SELECT total FROM orders WHERE id = o), 110000::bigint);
  INSERT INTO order_item_options (order_item_id, option_value_id) SELECT i, id FROM option_values WHERE name = 'Trân châu';
  PERFORM t_eq('topping nhân số lượng', (SELECT total FROM orders WHERE id = o), 124000::bigint);
  PERFORM t_rejects('hai mức đường', format($q$INSERT INTO order_item_options (order_item_id, option_value_id) SELECT %s, id FROM option_values WHERE name IN ('30%%', '50%%')$q$, i), 'OPTION_LIMIT');
  PERFORM t_rejects('tùy chọn không thuộc món', format($q$INSERT INTO order_item_options (order_item_id, option_value_id) SELECT %s, id FROM option_values WHERE name = 'Trân châu'$q$, t_item(t_order('DINE_IN'), 'BA01', 'Mặc định')), 'OPTION_UNAVAILABLE');
  PERFORM t_rejects('sửa giá dòng món', format($q$UPDATE order_items SET base_price = 1 WHERE id = %s$q$, i), 'ITEM_LOCKED');
  PERFORM t_rejects('sửa tổng trực tiếp', format($q$UPDATE orders SET subtotal = 1 WHERE id = %s$q$, o), 'ORDER_DERIVED');
  PERFORM t_rejects('đặt đã trả trực tiếp', format($q$UPDATE orders SET payment_status = 'PAID' WHERE id = %s$q$, o), 'ORDER_DERIVED');
  UPDATE product_variants SET price = 99000 WHERE id = t_var('CF03', 'M');
  PERFORM t_eq('đổi giá không đổi đơn cũ', (SELECT total FROM orders WHERE id = o), 124000::bigint);
  UPDATE product_variants SET price = 55000 WHERE id = t_var('CF03', 'M');

  -- Trạng thái
  PERFORM t_rejects('nhảy cóc trạng thái', format($q$UPDATE orders SET status = 'COMPLETED' WHERE id = %s$q$, o), 'ORDER_INVALID_TRANSITION');
  PERFORM t_rejects('pha khi chưa xác nhận', format($q$UPDATE order_items SET kitchen_status = 'PREPARING' WHERE id = %s$q$, i), 'ITEM_INVALID_TRANSITION');
  PERFORM t_rejects('hủy không lý do', format($q$UPDATE orders SET status = 'CANCELLED' WHERE id = %s$q$, o), 'order_cancel_reason');
  UPDATE orders SET status = 'CONFIRMED' WHERE id = o; UPDATE orders SET status = 'PREPARING' WHERE id = o;
  PERFORM t_eq('món vào pha', (SELECT kitchen_status FROM order_items WHERE id = i), 'PREPARING');
  PERFORM t_rejects('xóa món đã pha', format($q$DELETE FROM order_items WHERE id = %s$q$, i), 'ITEM_STARTED');
  PERFORM t_rejects('đổi số lượng món đã pha', format($q$UPDATE order_items SET quantity = 1 WHERE id = %s$q$, i), 'ITEM_STARTED');
  PERFORM t_rejects('thu ngân tự hủy món đã pha', format($q$UPDATE order_items SET kitchen_status = 'CANCELLED' WHERE id = %s$q$, i), 'PERMISSION_DENIED');
  PERFORM t_rejects('hủy đơn đã pha không người duyệt', format($q$UPDATE orders SET status = 'CANCELLED', cancel_reason = 'x' WHERE id = %s$q$, o), 'PERMISSION_DENIED');
  PERFORM t_rejects('lùi trạng thái', format($q$UPDATE orders SET status = 'PENDING' WHERE id = %s$q$, o), 'ORDER_INVALID_TRANSITION');

  -- Thanh toán
  PERFORM t_rejects('thu vượt tổng', format($q$INSERT INTO payments (order_id, method, amount, status) VALUES (%s, 'CARD', 124001, 'PAID')$q$, o), 'PAYMENT_EXCEEDS_TOTAL');
  PERFORM t_rejects('tiền mặt không có ca', format($q$INSERT INTO payments (order_id, method, amount, tendered, status) VALUES (%s, 'CASH', 1000, 1000, 'PAID')$q$, o), 'check constraint');
  PERFORM t_rejects('khách đưa thiếu', format($q$INSERT INTO payments (order_id, method, amount, tendered, status, cash_shift_id) VALUES (%s, 'CASH', 2000, 1000, 'PAID', t_shift())$q$, o), 'check constraint');
  INSERT INTO payments (order_id, method, amount, status, external_ref) VALUES (o, 'BANK_QR', 24000, 'PENDING', 'REF-1') RETURNING id INTO p;
  PERFORM t_eq('chờ chuyển khoản', (SELECT payment_status FROM orders WHERE id = o), 'PENDING');
  PERFORM t_rejects('thêm món khi chờ thanh toán', format($q$SELECT t_item(%s, 'CF01', 'M')$q$, o), 'ORDER_LOCKED');
  PERFORM t_rejects('hủy khi chờ thanh toán', format($q$UPDATE orders SET status = 'CANCELLED', cancel_reason = 'x', cancel_approved_by = t_emp('NV02') WHERE id = %s$q$, o), 'ORDER_CANCEL_PAID');
  UPDATE payments SET status = 'PAID' WHERE id = p;
  PERFORM t_eq('trả một phần chưa là đã trả', (SELECT payment_status FROM orders WHERE id = o), 'UNPAID');
  PERFORM t_rejects('trùng mã giao dịch', format($q$INSERT INTO payments (order_id, method, amount, status, external_ref) VALUES (%s, 'BANK_QR', 1000, 'PAID', 'REF-1')$q$, o), 'external_ref');
  INSERT INTO payments (order_id, method, amount, tendered, status, cash_shift_id) VALUES (o, 'CASH', 100000, 200000, 'PAID', t_shift()) RETURNING id INTO p;
  PERFORM t_eq('tiền thối', (SELECT change_due FROM payments WHERE id = p), 100000::bigint);
  PERFORM t_eq('đã trả đủ', (SELECT payment_status FROM orders WHERE id = o), 'PAID');
  PERFORM t_rejects('thêm món đơn đã trả', format($q$SELECT t_item(%s, 'CF01', 'M')$q$, o), 'ORDER_LOCKED');
  PERFORM t_rejects('xóa đơn', format($q$DELETE FROM orders WHERE id = %s$q$, o), 'ORDER_LOCKED');
  PERFORM t_rejects('hủy đơn đã trả', format($q$UPDATE orders SET status = 'CANCELLED', cancel_reason = 'x', cancel_approved_by = t_emp('NV02') WHERE id = %s$q$, o), 'ORDER_CANCEL_PAID');
  PERFORM t_rejects('sửa số tiền giao dịch', format($q$UPDATE payments SET amount = 1 WHERE id = %s$q$, p), 'PAYMENT_LOCKED');
  PERFORM t_rejects('xóa giao dịch', format($q$DELETE FROM payments WHERE id = %s$q$, p), 'PAYMENT_LOCKED');
  PERFORM t_rejects('tự đặt đã hoàn', format($q$UPDATE payments SET status = 'REFUNDED' WHERE id = %s$q$, p), 'PAYMENT_INVALID_TRANSITION');

  -- Hoàn tiền
  PERFORM t_rejects('hoàn không người duyệt', format($q$INSERT INTO payment_refunds (payment_id, method, amount, reason) VALUES (%s, 'CARD', 1000, 'x')$q$, p), 'approved_by|PERMISSION_DENIED');
  PERFORM t_rejects('thu ngân tự duyệt hoàn', format($q$INSERT INTO payment_refunds (payment_id, method, amount, reason, approved_by) VALUES (%s, 'CARD', 1000, 'x', t_emp('NV09'))$q$, p), 'PERMISSION_DENIED');
  INSERT INTO payment_refunds (payment_id, method, amount, reason, approved_by, cash_shift_id) VALUES (p, 'CASH', 40000, 'Món lỗi', t_emp('NV02'), t_shift());
  PERFORM t_eq('hoàn một phần vẫn đã trả', (SELECT payment_status FROM orders WHERE id = o), 'PAID');
  PERFORM t_rejects('hoàn vượt', format($q$INSERT INTO payment_refunds (payment_id, method, amount, reason, approved_by) VALUES (%s, 'CARD', 60001, 'x', t_emp('NV02'))$q$, p), 'REFUND_EXCEEDS');
  INSERT INTO payment_refunds (payment_id, method, amount, reason, approved_by) VALUES (p, 'CARD', 60000, 'Hoàn nốt', t_emp('NV02'));
  PERFORM t_eq('giao dịch hoàn hết', (SELECT status FROM payments WHERE id = p), 'REFUNDED');
  PERFORM t_rejects('sửa phiếu hoàn', 'UPDATE payment_refunds SET amount = 1', 'APPEND_ONLY');

  -- Đơn hủy không thu được
  o := t_order('TAKEAWAY'); PERFORM t_item(o, 'CF01', 'M');
  UPDATE orders SET status = 'CANCELLED', cancel_reason = 'Khách đổi ý' WHERE id = o;
  PERFORM t_rejects('thu đơn đã hủy', format('SELECT t_pay(%s)', o), 'ORDER_CANCELLED');

  -- Tách đơn và chuyển bàn
  o := t_order('DINE_IN'); i := t_item(o, 'CF03', 'M'); PERFORM t_item(o, 'BA01', 'Mặc định');
  INSERT INTO orders (channel, table_id, parent_order_id) SELECT 'DINE_IN', table_id, id FROM orders WHERE id = o RETURNING id INTO o2;
  UPDATE order_items SET order_id = o2 WHERE id = i;
  PERFORM t_eq('tách: đơn gốc', (SELECT total FROM orders WHERE id = o), 42000::bigint);
  PERFORM t_eq('tách: đơn mới', (SELECT total FROM orders WHERE id = o2), 55000::bigint);
  PERFORM t_rejects('chuyển món khác kênh', format('UPDATE order_items SET order_id = %s WHERE id = %s', t_order('TAKEAWAY'), i), 'ITEM_LOCKED');
  UPDATE orders SET table_id = (SELECT id FROM cafe_tables WHERE code = '09') WHERE id = o2;
  PERFORM t_eq('ghi chuyển bàn', (SELECT count(*) FROM order_table_moves WHERE order_id = o2), 1::bigint);

  -- Đơn 0 đồng
  INSERT INTO order_discounts (order_id, kind, amount, reason, approved_by) VALUES (o2, 'MANUAL', 55000, 'Mời khách', t_emp('NV02'));
  PERFORM t_eq('0 đồng chưa xác nhận', (SELECT payment_status FROM orders WHERE id = o2), 'UNPAID');
  UPDATE orders SET status = 'CONFIRMED' WHERE id = o2;
  PERFORM t_eq('0 đồng tính đã trả', (SELECT payment_status FROM orders WHERE id = o2), 'PAID');
  PERFORM t_rejects('thu ngân tự giảm giá', format($q$INSERT INTO order_discounts (order_id, kind, amount, reason, approved_by) VALUES (%s, 'MANUAL', 1000, 'x', t_emp('NV09'))$q$, o), 'PERMISSION_DENIED');
  PERFORM t_rejects('giảm quá tổng', format($q$INSERT INTO order_discounts (order_id, kind, amount, reason, approved_by) VALUES (%s, 'MANUAL', 42001, 'x', t_emp('NV02'))$q$, o), 'order_discount_limit');

  -- Xóa món đã bán, đặt bàn trùng giờ
  PERFORM t_rejects('xóa món đã có đơn', $q$DELETE FROM products WHERE sku = 'CF03'$q$, 'PRODUCT_HAS_ORDERS');
  INSERT INTO table_reservations (table_id, guest_name, guests, starts_at, ends_at) SELECT min(id), 'A', 2, now(), now() + interval '2 hours' FROM cafe_tables;
  PERFORM t_rejects('đặt bàn trùng giờ', $q$INSERT INTO table_reservations (table_id, guest_name, guests, starts_at, ends_at) SELECT min(id), 'B', 2, now() + interval '1 hour', now() + interval '3 hours' FROM cafe_tables$q$, 'conflicting key|exclusion');
END $$;
ROLLBACK;
