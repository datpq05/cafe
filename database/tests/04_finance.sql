\o /dev/null
BEGIN;
DO $$
DECLARE sh bigint; o bigint; p bigint; want bigint; t bigint;
BEGIN
  PERFORM set_config('app.employee_id', t_emp('NV09')::text, true);
  PERFORM t_rejects('hai ca mở cùng quầy', $q$INSERT INTO cash_shifts (opened_by, opening_cash) VALUES (t_emp('NV09'), 0)$q$, 'cash_shifts_one_open');
  PERFORM t_rejects('pha chế mở ca', $q$INSERT INTO cash_shifts (register, opened_by, opening_cash) VALUES ('POS-9', t_emp('NV05'), 0)$q$, 'PERMISSION_DENIED');
  -- Số liệu đối chiếu trên canvas: 1.000.000 + 1.480.000 - 55.000 - 120.000 = 2.305.000
  INSERT INTO cash_shifts (register, opened_by, opening_cash) VALUES ('POS-2', t_emp('NV09'), 1000000) RETURNING id INTO sh;
  o := t_order('DINE_IN');
  PERFORM t_item(o, 'CF03', 'M', 24); -- 1.320.000
  PERFORM t_item(o, 'BA02', 'Mặc định', 2); PERFORM t_item(o, 'DX01', 'M', 1); -- 96.000 + 65.000
  INSERT INTO order_discounts (order_id, kind, amount, reason, approved_by) VALUES (o, 'MANUAL', 1000, 'Làm tròn', t_emp('NV02'));
  INSERT INTO payments (order_id, method, amount, tendered, status, cash_shift_id) VALUES (o, 'CASH', 1480000, 1500000, 'PAID', sh) RETURNING id INTO p;
  INSERT INTO payment_refunds (payment_id, method, amount, reason, approved_by, cash_shift_id) VALUES (p, 'CASH', 55000, 'Món lỗi', t_emp('NV02'), sh);
  INSERT INTO cash_transactions (fund, direction, category_id, amount, cash_shift_id, note, created_by) SELECT 'CASH', 'OUT', id, 120000, sh, 'Mua đá', t_emp('NV09') FROM expense_categories WHERE code = 'OTHER' RETURNING id INTO t;
  PERFORM t_rejects('sửa phiếu chi', 'UPDATE cash_transactions SET amount = 1', 'APPEND_ONLY');
  PERFORM t_rejects('phiếu đảo sai số tiền', format($q$INSERT INTO cash_transactions (fund, direction, category_id, amount, reverses_id, note, created_by) SELECT 'CASH', 'IN', category_id, 1, id, 'x', created_by FROM cash_transactions WHERE id = %s$q$, t), 'CASH_INVALID');
  PERFORM t_rejects('chốt không đếm tiền', format($q$UPDATE cash_shifts SET status = 'CLOSED', closed_by = t_emp('NV09') WHERE id = %s$q$, sh), 'CASH_COUNT_REQUIRED');
  PERFORM t_rejects('lệch không lý do', format($q$UPDATE cash_shifts SET status = 'CLOSED', closed_by = t_emp('NV09'), counted_cash = 2290000 WHERE id = %s$q$, sh), 'CASH_REASON_REQUIRED');
  UPDATE cash_shifts SET status = 'CLOSED', closed_by = t_emp('NV09'), counted_cash = 2290000, reason = 'Thối nhầm', expected_cash = 1 WHERE id = sh;
  PERFORM t_eq('phải có', (SELECT expected_cash FROM cash_shifts WHERE id = sh), 2305000::bigint);
  PERFORM t_eq('chênh lệch', (SELECT difference FROM cash_shifts WHERE id = sh), -15000::bigint);
  PERFORM t_rejects('ghi vào ca đã chốt', format($q$INSERT INTO cash_transactions (fund, direction, category_id, amount, cash_shift_id, note, created_by) SELECT 'CASH', 'OUT', id, 1, %s, 'x', t_emp('NV09') FROM expense_categories WHERE code = 'OTHER'$q$, sh), 'CASH_SHIFT_CLOSED');
  PERFORM t_rejects('sửa số đếm', format('UPDATE cash_shifts SET counted_cash = 2305000 WHERE id = %s', sh), 'CASH_SHIFT_LOCKED');
  PERFORM t_rejects('mở lại ca', format($q$UPDATE cash_shifts SET status = 'OPEN' WHERE id = %s$q$, sh), 'CASH_SHIFT_LOCKED');
  PERFORM t_rejects('thu ngân tự duyệt lệch', format($q$UPDATE cash_shifts SET status = 'APPROVED', approved_by = t_emp('NV09') WHERE id = %s$q$, sh), 'PERMISSION_DENIED');
  UPDATE cash_shifts SET status = 'APPROVED', approved_by = t_emp('NV02') WHERE id = sh;

  -- Báo cáo khớp chứng từ gốc
  SELECT (SELECT sum(amount) FROM payments WHERE status IN ('PAID', 'REFUNDED')) - (SELECT coalesce(sum(amount), 0) FROM payment_refunds) INTO want;
  PERFORM t_eq('doanh thu thuần bằng tiền thu trừ hoàn', (SELECT sum(net_revenue)::bigint FROM v_daily_sales), want);
  PERFORM t_eq('kênh thanh toán cộng đủ', (SELECT sum(amount)::bigint FROM v_payment_methods), (SELECT sum(amount)::bigint FROM payments WHERE status IN ('PAID', 'REFUNDED')));
  PERFORM t_ok('lãi lỗ cộng đúng', (SELECT bool_and(profit_before_tax = revenue - cogs - payroll - operating - shrinkage + other_income) FROM v_profit_monthly));
  PERFORM t_ok('chi mua đá vào chi phí', (SELECT sum(operating) >= 120000 FROM v_profit_monthly));
  PERFORM t_eq('số bàn', (SELECT count(*) FROM v_table_status), 16::bigint);

  -- Hóa đơn điện tử
  PERFORM t_rejects('hóa đơn cho đơn chưa trả', $q$INSERT INTO einvoices (order_id, amount) SELECT id, total FROM orders WHERE payment_status = 'UNPAID' LIMIT 1$q$, 'EINVOICE_UNPAID');
  INSERT INTO einvoices (order_id, amount) VALUES (o, 1480000);
  UPDATE einvoices SET status = 'ISSUED', invoice_number = '0001', issued_at = now() WHERE order_id = o;
  PERFORM t_rejects('sửa hóa đơn đã phát hành', format('UPDATE einvoices SET amount = 1 WHERE order_id = %s', o), 'EINVOICE_LOCKED');
  PERFORM t_rejects('hai hóa đơn gốc', format('INSERT INTO einvoices (order_id, amount) VALUES (%s, 1)', o), 'duplicate key');
END $$;
ROLLBACK;
