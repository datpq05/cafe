\o /dev/null
BEGIN;
CREATE FUNCTION t_hand(c text) RETURNS numeric LANGUAGE sql STABLE AS $$ SELECT on_hand FROM ingredients WHERE code = c $$;
DO $$
DECLARE o bigint; i bigint; d bigint; l bigint; b1 numeric; b2 numeric; b3 numeric; cup numeric; straw numeric; val bigint; g ingredients;
BEGIN
  PERFORM set_config('app.employee_id', t_emp('NV02')::text, true);
  b1 := t_hand('NL01'); b2 := t_hand('NL02'); b3 := t_hand('NL03'); cup := t_hand('BB01'); straw := t_hand('BB02');
  o := t_order('TAKEAWAY'); i := t_item(o, 'CF03', 'M');
  PERFORM t_eq('chưa pha chưa trừ', t_hand('NL01'), b1);
  UPDATE orders SET status = 'CONFIRMED' WHERE id = o; UPDATE orders SET status = 'PREPARING' WHERE id = o;
  PERFORM t_eq('cà phê', b1 - t_hand('NL01'), 18::numeric);
  PERFORM t_eq('sữa', b2 - t_hand('NL02'), 180::numeric);
  PERFORM t_eq('đường', b3 - t_hand('NL03'), 10::numeric);
  PERFORM t_eq('ly', cup - t_hand('BB01'), 1::numeric);
  PERFORM t_eq('ống hút', straw - t_hand('BB02'), 1::numeric);
  PERFORM t_eq('giá vốn latte mang đi', (SELECT cost_amount FROM order_items WHERE id = i), 16050::bigint);
  UPDATE orders SET status = 'READY' WHERE id = o;
  PERFORM t_eq('trừ đúng một lần', b1 - t_hand('NL01'), 18::numeric);
  o := t_order('DINE_IN'); i := t_item(o, 'CF03', 'M');
  INSERT INTO order_item_options (order_item_id, option_value_id) SELECT i, id FROM option_values WHERE name = '50%';
  UPDATE orders SET status = 'CONFIRMED' WHERE id = o; UPDATE orders SET status = 'PREPARING' WHERE id = o;
  PERFORM t_eq('tại chỗ không trừ ly', cup - t_hand('BB01'), 1::numeric);
  PERFORM t_eq('50% đường trừ nửa', b3 - t_hand('NL03'), 15::numeric);

  -- Hủy đơn đã pha: không hoàn kho
  b1 := t_hand('NL01');
  UPDATE orders SET status = 'CANCELLED', cancel_reason = 'Pha sai', cancel_approved_by = t_emp('NV02') WHERE id = o;
  PERFORM t_eq('hủy không hoàn kho', t_hand('NL01'), b1);

  -- Nhập theo thùng và giá vốn bình quân
  SELECT * INTO g FROM ingredients WHERE code = 'NL02';
  INSERT INTO stock_documents (kind, supplier_id, created_by) SELECT 'RECEIPT', min(id), t_emp('NV02') FROM suppliers RETURNING id INTO d;
  PERFORM t_rejects('ghi phiếu rỗng', format($q$UPDATE stock_documents SET status = 'POSTED' WHERE id = %s$q$, d), 'STOCK_DOC_EMPTY');
  INSERT INTO stock_document_lines (document_id, ingredient_id, purchase_unit_id, quantity, unit_price) SELECT d, g.id, u.id, 2, 600000 FROM purchase_units u WHERE u.ingredient_id = g.id RETURNING id INTO l;
  UPDATE stock_documents SET status = 'POSTED' WHERE id = d;
  PERFORM t_eq('quy đổi thùng', t_hand('NL02'), g.on_hand + 24000);
  PERFORM t_eq('cộng giá trị', (SELECT stock_value FROM ingredients WHERE id = g.id), g.stock_value + 1200000);
  PERFORM t_rejects('sửa phiếu đã ghi', format($q$UPDATE stock_documents SET invoice_no = 'x' WHERE id = %s$q$, d), 'STOCK_DOC_LOCKED');
  PERFORM t_rejects('sửa dòng đã ghi', format('UPDATE stock_document_lines SET quantity = 1 WHERE id = %s', l), 'STOCK_DOC_LOCKED');
  PERFORM t_rejects('xóa phiếu đã ghi', format('DELETE FROM stock_documents WHERE id = %s', d), 'STOCK_DOC_LOCKED');
  INSERT INTO stock_documents (kind, supplier_id, created_by) SELECT 'RECEIPT', min(id), t_emp('NV02') FROM suppliers RETURNING id INTO d;
  PERFORM t_rejects('đơn vị của nguyên liệu khác', format('INSERT INTO stock_document_lines (document_id, ingredient_id, purchase_unit_id, quantity, unit_price) SELECT %s, %s, id, 1, 1 FROM purchase_units WHERE ingredient_id <> %s LIMIT 1', d, g.id, g.id), 'foreign key');

  -- Kiểm kho
  INSERT INTO stock_documents (kind, created_by) VALUES ('COUNT', t_emp('NV03')) RETURNING id INTO d;
  INSERT INTO stock_document_lines (document_id, ingredient_id, actual_quantity) SELECT d, id, on_hand - 300 FROM ingredients WHERE code = 'NL01' RETURNING id INTO l;
  PERFORM t_rejects('kiểm chưa duyệt', format($q$UPDATE stock_documents SET status = 'POSTED' WHERE id = %s$q$, d), 'PERMISSION_DENIED');
  PERFORM t_rejects('lệch không nguyên nhân', format($q$UPDATE stock_documents SET status = 'POSTED', approved_by = t_emp('NV02') WHERE id = %s$q$, d), 'STOCK_LINE_INVALID');
  UPDATE stock_document_lines SET reason = 'Chỉnh máy xay' WHERE id = l;
  b1 := t_hand('NL01');
  UPDATE stock_documents SET status = 'POSTED', approved_by = t_emp('NV02') WHERE id = d;
  PERFORM t_eq('biến động bằng chênh lệch', b1 - t_hand('NL01'), 300::numeric);

  -- Hủy hàng, sổ chỉ thêm
  PERFORM t_rejects('hủy hàng không lý do', $q$INSERT INTO stock_documents (kind, created_by) VALUES ('WASTE', t_emp('NV03'))$q$, 'check constraint');
  PERFORM t_rejects('sửa sổ kho', 'UPDATE stock_movements SET quantity = 0', 'APPEND_ONLY');
  PERFORM t_rejects('tự ghi sổ kho', format($q$INSERT INTO stock_movements (ingredient_id, kind, quantity, value, document_line_id) VALUES (%s, 'WASTE', -1, -1, %s)$q$, g.id, l), 'STOCK_DIRECT_EDIT');
  PERFORM t_rejects('sửa tồn trực tiếp', 'UPDATE ingredients SET on_hand = 1', 'STOCK_DIRECT_EDIT');

  -- Bán khi thiếu nguyên liệu: vẫn chạy, tồn âm, được cảnh báo
  INSERT INTO stock_documents (kind, reason, created_by) VALUES ('WASTE', 'Hỏng', t_emp('NV03')) RETURNING id INTO d;
  INSERT INTO stock_document_lines (document_id, ingredient_id, quantity) SELECT d, id, on_hand FROM ingredients WHERE code = 'NL06';
  UPDATE stock_documents SET status = 'POSTED', approved_by = t_emp('NV02') WHERE id = d;
  PERFORM t_eq('xuất hết thì giá trị về 0', (SELECT stock_value FROM ingredients WHERE code = 'NL06'), 0::bigint);
  PERFORM t_ok('món báo không còn pha được', (SELECT NOT available FROM v_variant_availability WHERE variant_id = t_var('TR03', 'M') AND channel = 'DINE_IN'));
  o := t_order('DINE_IN'); PERFORM t_item(o, 'TR03', 'M');
  UPDATE orders SET status = 'CONFIRMED' WHERE id = o; UPDATE orders SET status = 'PREPARING' WHERE id = o;
  PERFORM t_eq('cảnh báo tồn âm', (SELECT stock_state FROM v_stock_status WHERE code = 'NL06'), 'NEGATIVE');

  -- Công nợ và đối soát toàn kho
  PERFORM t_ok('tồn khớp sổ', NOT EXISTS (SELECT 1 FROM ingredients x LEFT JOIN (SELECT ingredient_id, sum(quantity) q, sum(value) v FROM stock_movements GROUP BY 1) m ON m.ingredient_id = x.id
    WHERE x.on_hand <> coalesce(m.q, 0) OR x.stock_value <> coalesce(m.v, 0)));
  val := (SELECT debt FROM v_supplier_debt WHERE name LIKE 'Tiệm%');
  PERFORM t_eq('nợ tiệm bánh', val, 1720000::bigint);
  INSERT INTO cash_transactions (fund, direction, category_id, amount, supplier_id, note, created_by)
  SELECT 'BANK', 'OUT', c.id, 1000000, s.id, 'Trả nợ', t_emp('NV02') FROM expense_categories c, suppliers s WHERE c.code = 'PURCHASE' AND s.name LIKE 'Tiệm%';
  PERFORM t_eq('trả nợ', (SELECT debt FROM v_supplier_debt WHERE name LIKE 'Tiệm%'), 720000::bigint);
END $$;
ROLLBACK;
