\o /dev/null
BEGIN;
DO $$
DECLARE c bigint; o bigint; p bigint; bal bigint;
  pr CONSTANT text := $q$INSERT INTO order_discounts (order_id, kind, promotion_id, amount) SELECT %s, 'PROMOTION', id, 0 FROM promotions WHERE code = '%s'$q$;
BEGIN
  PERFORM set_config('app.employee_id', t_emp('NV02')::text, true);
  INSERT INTO customers (full_name, phone) VALUES ('Khách thử', '0000009999') RETURNING id INTO c;
  PERFORM t_rejects('tự đặt điểm', format('UPDATE customers SET points_balance = 999 WHERE id = %s', c), 'POINTS_DERIVED');
  PERFORM t_rejects('tự ghi điểm cộng', format($q$INSERT INTO points_ledger (customer_id, order_id, kind, points) SELECT %s, min(id), 'EARN', 5 FROM orders$q$, c), 'POINTS_DERIVED');

  -- Hoàn thành trước, trả sau
  o := t_order('DINE_IN', c); PERFORM t_item(o, 'CF03', 'M', 2);
  PERFORM t_finish(o);
  PERFORM t_eq('hoàn thành chưa trả: 0 điểm', (SELECT points_balance FROM customers WHERE id = c), 0::bigint);
  p := t_pay(o);
  PERFORM t_eq('đủ hai điều kiện: 11 điểm', (SELECT points_balance FROM customers WHERE id = c), 11::bigint);
  PERFORM t_eq('tổng chi', (SELECT total_spent FROM customers WHERE id = c), 110000::bigint);
  -- Trả trước, hoàn thành sau
  o := t_order('TAKEAWAY', c); PERFORM t_item(o, 'CF03', 'M'); PERFORM t_pay(o);
  PERFORM t_eq('trả chưa hoàn thành: giữ nguyên', (SELECT points_balance FROM customers WHERE id = c), 11::bigint);
  PERFORM t_finish(o);
  PERFORM t_eq('cộng đúng một lần', (SELECT points_balance FROM customers WHERE id = c), 16::bigint);
  -- Hoàn toàn bộ thì thu lại điểm
  INSERT INTO payment_refunds (payment_id, method, amount, reason, approved_by) VALUES (p, 'BANK_QR', 110000, 'Hoàn', t_emp('NV02'));
  PERFORM t_eq('thu lại điểm', (SELECT points_balance FROM customers WHERE id = c), 5::bigint);

  -- Đổi điểm
  INSERT INTO points_ledger (customer_id, kind, points, reason, created_by) VALUES (c, 'ADJUST', 235, 'Kiểm thử', t_emp('NV02'));
  PERFORM t_rejects('đổi quá số điểm', format($q$INSERT INTO reward_redemptions (reward_id, customer_id, expires_at) SELECT id, %s, now() FROM rewards WHERE points_cost = 300$q$, c), 'POINTS_INSUFFICIENT');
  INSERT INTO reward_redemptions (reward_id, customer_id, expires_at) SELECT id, c, now() FROM rewards WHERE points_cost = 50;
  PERFORM t_eq('đổi topping', (SELECT points_balance FROM customers WHERE id = c), 190::bigint);
  o := t_order('DINE_IN', c); PERFORM t_item(o, 'CF03', 'M');
  INSERT INTO points_ledger (customer_id, order_id, kind, points) VALUES (c, o, 'REDEEM_ORDER', -40);
  PERFORM t_eq('điểm giảm tiền', (SELECT total FROM orders WHERE id = o), 51000::bigint);
  UPDATE orders SET status = 'CANCELLED', cancel_reason = 'Đổi ý' WHERE id = o;
  PERFORM t_eq('hủy đơn trả lại điểm', (SELECT points_balance FROM customers WHERE id = c), 190::bigint);

  -- Dùng phiếu quà trên đơn
  INSERT INTO points_ledger (customer_id, kind, points, reason, created_by) VALUES (c, 'ADJUST', 200, 'Kiểm thử', t_emp('NV02'));
  INSERT INTO reward_redemptions (reward_id, customer_id, expires_at) SELECT id, c, now() FROM rewards WHERE points_cost = 200 RETURNING id INTO bal;
  o := t_order('DINE_IN', c); PERFORM t_item(o, 'CF03', 'M');
  PERFORM t_rejects('phiếu của khách khác', format('INSERT INTO order_discounts (order_id, kind, redemption_id) VALUES (%s, ''REWARD'', %s)', (SELECT max(id) FROM orders WHERE status = 'PENDING' AND customer_id <> c), bal), 'REWARD_INVALID');
  INSERT INTO order_discounts (order_id, kind, redemption_id) VALUES (o, 'REWARD', bal);
  PERFORM t_eq('phiếu giảm 20.000đ', (SELECT total FROM orders WHERE id = o), 35000::bigint);
  PERFORM t_rejects('tự đánh dấu phiếu chưa dùng', format('UPDATE reward_redemptions SET used_at = NULL, used_order_id = NULL WHERE id = %s', bal), 'REWARD_INVALID');
  UPDATE orders SET status = 'CANCELLED', cancel_reason = 'Đổi ý' WHERE id = o;
  PERFORM t_ok('hủy đơn trả lại phiếu', (SELECT used_at IS NULL FROM reward_redemptions WHERE id = bal));

  -- Khuyến mãi
  o := t_order('DINE_IN', c); PERFORM t_item(o, 'CF03', 'M');
  PERFORM t_rejects('mã hết hạn', format(pr, o, 'HETHAN'), 'PROMO_EXPIRED');
  PERFORM t_rejects('chưa tới ngày', format(pr, o, 'COMBOSANG'), 'PROMO_EXPIRED');
  PERFORM t_rejects('chưa đủ tối thiểu', format(pr, o, 'CHAOBAN'), 'PROMO_MIN_ORDER');
  PERFORM t_rejects('chưa đủ hạng', format(pr, o, 'SINHNHAT'), 'PROMO_TIER');
  PERFORM t_rejects('không có món áp dụng', format(pr, o, 'BANH5K'), 'PROMO_NOT_APPLICABLE');
  EXECUTE format(pr, o, 'MOTLUOT');
  PERFORM t_eq('giảm 5.000đ', (SELECT total FROM orders WHERE id = o), 50000::bigint);
  PERFORM t_rejects('dùng chung mã không cho phép', format(pr, o, 'GIAM10'), 'PROMO_NOT_STACKABLE');
  p := t_order('DINE_IN'); PERFORM t_item(p, 'CF01', 'M');
  PERFORM t_rejects('hết lượt', format(pr, p, 'MOTLUOT'), 'PROMO_USED_UP');
  UPDATE orders SET status = 'CANCELLED', cancel_reason = 'Đổi ý' WHERE id = o;
  PERFORM t_eq('hủy đơn trả lượt', (SELECT used_count FROM promotions WHERE code = 'MOTLUOT'), 0);
  -- Phần trăm tự tính lại khi thêm món; tối thiểu được kiểm tra lại khi bớt món
  o := t_order('DINE_IN', c); PERFORM t_item(o, 'CF03', 'M');
  EXECUTE format(pr, o, 'GIAM10');
  PERFORM t_eq('10%', (SELECT discount_amount FROM orders WHERE id = o), 5500::bigint);
  p := t_item(o, 'CF03', 'M');
  PERFORM t_eq('tính lại 10%', (SELECT discount_amount FROM orders WHERE id = o), 11000::bigint);
  EXECUTE format(pr, o, 'TOPPING');
  PERFORM t_rejects('bớt món làm mất điều kiện', format('DELETE FROM order_items WHERE order_id = %s', o), 'PROMO');
  PERFORM t_rejects('sửa số tiền giảm trực tiếp', format('UPDATE order_discounts SET amount = 1 WHERE order_id = %s', o), 'DISCOUNT_LOCKED');
  -- Mỗi khách một lượt
  o := t_order('DINE_IN', c); PERFORM t_item(o, 'CF03', 'M', 2); EXECUTE format(pr, o, 'CHAOBAN');
  o := t_order('DINE_IN', c); PERFORM t_item(o, 'CF03', 'M', 2);
  PERFORM t_rejects('khách dùng lần hai', format(pr, o, 'CHAOBAN'), 'PROMO_USED_UP');
  -- Điểm khớp sổ cho mọi khách
  PERFORM t_ok('điểm khớp sổ', NOT EXISTS (SELECT 1 FROM customers x WHERE points_balance <> coalesce((SELECT sum(points) FROM points_ledger WHERE customer_id = x.id), 0)));
END $$;
ROLLBACK;
