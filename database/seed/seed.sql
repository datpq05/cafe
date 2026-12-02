-- Dữ liệu mẫu hư cấu cho môi trường phát triển. Chỉ chạy một lần trên database trống.
-- Nhân viên mẫu không có mật khẩu hay PIN; backend tự đặt bản băm khi tạo tài khoản thử.
DO $$ BEGIN IF EXISTS (SELECT 1 FROM employees) THEN RAISE EXCEPTION 'Database đã có dữ liệu, không nạp mẫu lần hai'; END IF; END $$;

INSERT INTO employees (code, full_name, phone, position, employment_type, has_insurance, hired_on) VALUES
  ('NV01', 'Chủ quán mẫu', '0000000001', 'Chủ quán', 'FULL_TIME', false, '2025-01-01'),
  ('NV02', 'Trần Minh Anh', '0000000002', 'Quản lý', 'FULL_TIME', true, '2025-02-01'),
  ('NV03', 'Lê Quốc Huy', '0000000003', 'Pha chế trưởng', 'FULL_TIME', true, '2025-03-01'),
  ('NV04', 'Phạm Thu Hà', '0000000004', 'Thu ngân', 'FULL_TIME', true, '2025-03-15'),
  ('NV05', 'Nguyễn Bảo Ngọc', '0000000005', 'Pha chế', 'PART_TIME', false, '2025-06-01'),
  ('NV06', 'Võ Gia Khánh', '0000000006', 'Phục vụ', 'PART_TIME', false, '2025-06-01'),
  ('NV07', 'Đỗ Thanh Trúc', '0000000007', 'Phục vụ', 'PART_TIME', false, '2025-07-01'),
  ('NV08', 'Hoàng Đức Long', '0000000008', 'Pha chế', 'PART_TIME', false, '2025-07-01'),
  ('NV09', 'Bùi Khánh Linh', '0000000009', 'Thu ngân', 'PART_TIME', false, '2025-08-01'),
  ('NV10', 'Mai Nhật Nam', '0000000010', 'Phục vụ', 'PART_TIME', false, '2026-01-01');
INSERT INTO employee_roles (employee_id, role_id)
SELECT e.id, r.id FROM employees e JOIN roles r ON r.code = CASE
  WHEN e.position = 'Chủ quán' THEN 'OWNER' WHEN e.position = 'Quản lý' THEN 'MANAGER' WHEN e.position = 'Thu ngân' THEN 'CASHIER'
  WHEN e.position LIKE 'Pha chế%' THEN 'BARISTA' ELSE 'SERVER' END;
SELECT set_config('app.employee_id', (SELECT id::text FROM employees WHERE code = 'NV02'), true) \g /dev/null

INSERT INTO compensations (employee_id, valid_from, pay_type, amount, standard_days, allowance)
SELECT e.id, e.hired_on, v.t, v.a, v.d, v.al FROM (VALUES
  ('NV02', 'MONTHLY', 12000000, 26, 1000000), ('NV03', 'MONTHLY', 10400000, 26, 500000), ('NV04', 'MONTHLY', 8320000, 26, 500000),
  ('NV05', 'HOURLY', 27000, NULL, 200000), ('NV06', 'HOURLY', 26000, NULL, 200000), ('NV07', 'HOURLY', 26000, NULL, 200000),
  ('NV08', 'HOURLY', 27000, NULL, 200000), ('NV09', 'HOURLY', 27000, NULL, 200000), ('NV10', 'HOURLY', 26000, NULL, 200000)
) v(c, t, a, d, al) JOIN employees e ON e.code = v.c;

-- Thực đơn
-- Ảnh: Pexels (giấy phép Pexels) lưu trên Cloudinary; nguồn từng ảnh ở docs/menu-images.md, tải lại bằng scripts/dev/seed-menu-images.py
INSERT INTO categories (name, display_order, image_url) VALUES
  ('Cà phê', 1, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196826/artisan-cafe/products/cf03.jpg'),
  ('Trà', 2, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196830/artisan-cafe/products/tr01.jpg'),
  ('Trà sữa', 3, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196835/artisan-cafe/products/ts01.jpg'),
  ('Đá xay', 4, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196843/artisan-cafe/products/dx02.jpg'),
  ('Nước ép', 5, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196845/artisan-cafe/products/ne01.jpg'),
  ('Bánh ngọt', 6, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196852/artisan-cafe/products/ba03.jpg'),
  ('Bánh mặn', 7, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196854/artisan-cafe/products/bm01.jpg'),
  ('Sữa chua', 8, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196859/artisan-cafe/products/sc02.jpg');
INSERT INTO products (category_id, sku, name, badge, station, image_url)
SELECT c.id, v.sku, v.n, v.b, CASE WHEN v.cat LIKE 'Bánh%' THEN 'BAKERY' ELSE 'BAR' END, v.img FROM (VALUES
  ('Cà phê', 'CF01', 'Cà phê sữa đá', 'BEST', 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196823/artisan-cafe/products/cf01.jpg'), ('Cà phê', 'CF02', 'Bạc xỉu', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196824/artisan-cafe/products/cf02.jpg'), ('Cà phê', 'CF03', 'Artisan Latte', 'BEST', 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196826/artisan-cafe/products/cf03.jpg'),
  ('Cà phê', 'CF04', 'Caramel Macchiato', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196827/artisan-cafe/products/cf04.jpg'), ('Cà phê', 'CF05', 'Espresso Tonic', 'POPULAR', 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196829/artisan-cafe/products/cf05.jpg'),
  ('Trà', 'TR01', 'Trà đào cam sả', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196830/artisan-cafe/products/tr01.jpg'), ('Trà', 'TR02', 'Trà vải', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196832/artisan-cafe/products/tr02.jpg'), ('Trà', 'TR03', 'Matcha latte đá', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196834/artisan-cafe/products/tr03.jpg'),
  ('Trà sữa', 'TS01', 'Trà sữa oolong', 'NEW', 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196835/artisan-cafe/products/ts01.jpg'), ('Trà sữa', 'TS02', 'Trà sữa đường đen', 'BEST', 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196838/artisan-cafe/products/ts02.jpg'), ('Trà sữa', 'TS03', 'Trà sữa lài', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196840/artisan-cafe/products/ts03.jpg'),
  ('Đá xay', 'DX01', 'Cookie đá xay', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196841/artisan-cafe/products/dx01.jpg'), ('Đá xay', 'DX02', 'Matcha đá xay', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196843/artisan-cafe/products/dx02.jpg'), ('Nước ép', 'NE01', 'Nước cam', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196845/artisan-cafe/products/ne01.jpg'), ('Nước ép', 'NE02', 'Nước dưa hấu', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196847/artisan-cafe/products/ne02.jpg'),
  ('Bánh ngọt', 'BA01', 'Bánh su matcha', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196849/artisan-cafe/products/ba01.jpg'), ('Bánh ngọt', 'BA02', 'Croissant hạnh nhân', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196851/artisan-cafe/products/ba02.jpg'), ('Bánh ngọt', 'BA03', 'Tiramisu', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196852/artisan-cafe/products/ba03.jpg'),
  ('Bánh mặn', 'BM01', 'Bánh mì phô mai', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196854/artisan-cafe/products/bm01.jpg'), ('Bánh mặn', 'BM02', 'Sandwich gà', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196855/artisan-cafe/products/bm02.jpg'), ('Sữa chua', 'SC01', 'Sữa chua đá', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196857/artisan-cafe/products/sc01.jpg'), ('Sữa chua', 'SC02', 'Sữa chua trái cây', NULL, 'https://res.cloudinary.com/dzvxgyg88/image/upload/v1796196859/artisan-cafe/products/sc02.jpg')
) v(cat, sku, n, b, img) JOIN categories c ON c.name = v.cat;
UPDATE products SET status = 'SOLD_OUT' WHERE sku = 'BA03';
INSERT INTO product_variants (product_id, name, price)
SELECT p.id, s.n, v.m + s.d FROM (VALUES
  ('CF01', 35000), ('CF02', 39000), ('CF03', 55000), ('CF04', 62000), ('CF05', 59000), ('TR01', 49000), ('TR02', 49000), ('TR03', 60000),
  ('TS01', 52000), ('TS02', 58000), ('TS03', 48000), ('DX01', 65000), ('DX02', 65000), ('NE01', 45000), ('NE02', 42000)
) v(sku, m) JOIN products p ON p.sku = v.sku CROSS JOIN (VALUES ('S', -6000), ('M', 0), ('L', 7000)) s(n, d);
INSERT INTO product_variants (product_id, name, price)
SELECT p.id, 'Mặc định', v.m FROM (VALUES ('BA01', 42000), ('BA02', 48000), ('BA03', 55000), ('BM01', 38000), ('BM02', 52000), ('SC01', 35000), ('SC02', 42000)) v(sku, m) JOIN products p ON p.sku = v.sku;

INSERT INTO option_groups (name, kind, min_select, max_select) VALUES ('Mức đường', 'SUGAR', 0, 1), ('Mức đá', 'ICE', 0, 1), ('Topping', 'TOPPING', 0, 4);
INSERT INTO option_values (group_id, name, price, is_default, display_order)
SELECT g.id, v.n, v.p, v.d, v.o FROM (VALUES
  ('Mức đường', '0%', 0, false, 1), ('Mức đường', '30%', 0, false, 2), ('Mức đường', '50%', 0, false, 3), ('Mức đường', '70%', 0, false, 4), ('Mức đường', '100%', 0, true, 5),
  ('Mức đá', 'Nóng', 0, false, 1), ('Mức đá', 'Không đá', 0, false, 2), ('Mức đá', 'Ít đá', 0, false, 3), ('Mức đá', 'Đá vừa', 0, true, 4), ('Mức đá', 'Nhiều đá', 0, false, 5),
  ('Topping', 'Trân châu', 7000, false, 1), ('Topping', 'Kem phô mai', 12000, false, 2), ('Topping', 'Kem tươi', 8000, false, 3), ('Topping', 'Sương sáo', 6000, false, 4)
) v(g, n, p, d, o) JOIN option_groups g ON g.name = v.g;
INSERT INTO product_option_groups SELECT p.id, g.id FROM products p CROSS JOIN option_groups g WHERE p.station = 'BAR';

-- Kho và công thức
INSERT INTO ingredients (code, name, kind, unit, min_stock, waste_limit_percent) VALUES
  ('NL01', 'Cà phê hạt blend', 'RAW', 'g', 5000, 2), ('NL02', 'Sữa tươi', 'RAW', 'ml', 20000, 3), ('NL03', 'Đường', 'RAW', 'g', 3000, 2), ('NL04', 'Sữa đặc', 'RAW', 'g', 3000, 2),
  ('NL05', 'Trà oolong', 'RAW', 'g', 2000, 2), ('NL06', 'Bột matcha', 'RAW', 'g', 1000, 2), ('NL07', 'Trân châu', 'SEMI_FINISHED', 'g', 3000, 5), ('NL08', 'Kem phô mai', 'SEMI_FINISHED', 'g', 1000, 5),
  ('NL09', 'Sữa yến mạch', 'RAW', 'ml', 6000, 3), ('NL10', 'Trà đào', 'RAW', 'g', 1500, 2), ('BB01', 'Ly 500ml kèm nắp', 'PACKAGING', 'pcs', 500, 1), ('BB02', 'Ống hút', 'PACKAGING', 'pcs', 500, 1),
  ('HB01', 'Bánh su matcha thành phẩm', 'RESALE', 'pcs', 10, 5), ('HB02', 'Croissant thành phẩm', 'RESALE', 'pcs', 10, 5);
INSERT INTO purchase_units (ingredient_id, name, factor)
SELECT g.id, v.u, v.f FROM (VALUES ('NL01', 'kg', 1000), ('NL02', 'thùng 12 lít', 12000), ('NL03', 'kg', 1000), ('NL04', 'kg', 1000), ('NL05', 'kg', 1000), ('NL06', 'kg', 1000),
  ('NL07', 'kg', 1000), ('NL08', 'kg', 1000), ('NL09', 'lít', 1000), ('NL10', 'kg', 1000), ('BB01', 'cây 100 cái', 100), ('BB02', 'gói 100 cái', 100)) v(c, u, f) JOIN ingredients g ON g.code = v.c;

INSERT INTO recipe_items (variant_id, ingredient_id, quantity, applies_to)
SELECT pv.id, g.id, v.q * CASE WHEN v.a = 'TAKEAWAY' THEN 1 ELSE CASE pv.name WHEN 'S' THEN 0.8 WHEN 'L' THEN 1.2 ELSE 1 END END, v.a
FROM (VALUES
  ('CF01', 'NL01', 20, 'ALL'), ('CF01', 'NL04', 25, 'ALL'), ('CF02', 'NL01', 12, 'ALL'), ('CF02', 'NL02', 90, 'ALL'), ('CF02', 'NL04', 25, 'ALL'),
  ('CF03', 'NL01', 18, 'ALL'), ('CF03', 'NL02', 180, 'ALL'), ('CF03', 'NL03', 10, 'ALL'), ('CF04', 'NL01', 18, 'ALL'), ('CF04', 'NL02', 180, 'ALL'), ('CF04', 'NL03', 15, 'ALL'),
  ('CF05', 'NL01', 18, 'ALL'), ('TR01', 'NL10', 15, 'ALL'), ('TR01', 'NL03', 20, 'ALL'), ('TR03', 'NL06', 5, 'ALL'), ('TR03', 'NL02', 180, 'ALL'),
  ('TS01', 'NL05', 8, 'ALL'), ('TS01', 'NL02', 120, 'ALL'), ('TS01', 'NL03', 15, 'ALL'), ('TS02', 'NL02', 180, 'ALL'), ('TS02', 'NL07', 50, 'ALL'), ('TS02', 'NL03', 25, 'ALL')
) v(sku, ing, q, a) JOIN products p ON p.sku = v.sku JOIN product_variants pv ON pv.product_id = p.id JOIN ingredients g ON g.code = v.ing;
INSERT INTO recipe_items (variant_id, ingredient_id, quantity, applies_to)
SELECT pv.id, g.id, 1, 'TAKEAWAY' FROM products p JOIN product_variants pv ON pv.product_id = p.id CROSS JOIN ingredients g WHERE p.station = 'BAR' AND g.code IN ('BB01', 'BB02');
INSERT INTO recipe_items (variant_id, ingredient_id, quantity)
SELECT pv.id, g.id, 1 FROM (VALUES ('BA01', 'HB01'), ('BA02', 'HB02')) v(s, i) JOIN products p ON p.sku = v.s JOIN product_variants pv ON pv.product_id = p.id JOIN ingredients g ON g.code = v.i;
INSERT INTO option_recipe_items SELECT o.id, g.id, v.q FROM (VALUES ('Trân châu', 'NL07', 50), ('Kem phô mai', 'NL08', 30)) v(o, i, q) JOIN option_values o ON o.name = v.o JOIN ingredients g ON g.code = v.i;
INSERT INTO option_scales SELECT o.id, g.id, rtrim(o.name, '%')::int FROM option_values o JOIN option_groups og ON og.id = o.group_id CROSS JOIN ingredients g WHERE og.kind = 'SUGAR' AND g.code = 'NL03';

INSERT INTO suppliers (name, supplies, payment_term_days) VALUES ('Kho nguyên liệu Minh Phát', 'Cà phê, sữa, ly', 15), ('Tiệm bánh An', 'Bánh tươi', 7), ('Trà Bảo Lâm', 'Trà', 0);
INSERT INTO stock_documents (kind, supplier_id, invoice_no, created_by)
SELECT 'RECEIPT', s.id, 'MAU-001', e.id FROM suppliers s, employees e WHERE s.name LIKE 'Kho%' AND e.code = 'NV02';
INSERT INTO stock_document_lines (document_id, ingredient_id, purchase_unit_id, quantity, unit_price, lot_code, expires_on)
SELECT d.id, g.id, u.id, v.q, v.p, 'LO-1', business_date() + v.days FROM (VALUES
  ('NL01', 20, 420000, 80), ('NL02', 8, 408000, 10), ('NL03', 10, 22000, 300), ('NL04', 10, 60000, 200), ('NL05', 4, 260000, 160), ('NL06', 2, 1150000, 120),
  ('NL07', 6, 60000, 5), ('NL08', 3, 180000, 7), ('NL09', 2, 68000, 45), ('NL10', 3, 180000, 150), ('BB01', 8, 190000, 900), ('BB02', 8, 25000, 900)) v(c, q, p, days)
JOIN ingredients g ON g.code = v.c JOIN purchase_units u ON u.ingredient_id = g.id CROSS JOIN stock_documents d;
UPDATE stock_documents SET status = 'POSTED' WHERE invoice_no = 'MAU-001';
INSERT INTO stock_documents (kind, supplier_id, invoice_no, created_by)
SELECT 'RECEIPT', s.id, 'MAU-002', e.id FROM suppliers s, employees e WHERE s.name LIKE 'Tiệm%' AND e.code = 'NV02';
INSERT INTO stock_document_lines (document_id, ingredient_id, quantity, unit_price, expires_on)
SELECT d.id, g.id, v.q, v.p, business_date() + 2 FROM (VALUES ('HB01', 40, 19000), ('HB02', 40, 24000)) v(c, q, p) JOIN ingredients g ON g.code = v.c JOIN stock_documents d ON d.invoice_no = 'MAU-002';
UPDATE stock_documents SET status = 'POSTED' WHERE invoice_no = 'MAU-002';

-- Bàn, khách, khuyến mãi
INSERT INTO areas (name, display_order) VALUES ('Tầng 1', 1), ('Tầng 2', 2), ('Sân vườn', 3);
INSERT INTO cafe_tables (area_id, code, seats) SELECT (SELECT id FROM areas WHERE name = 'Tầng 1'), lpad(n::text, 2, '0'), CASE WHEN n % 5 = 0 THEN 6 WHEN n % 2 = 0 THEN 2 ELSE 4 END FROM generate_series(1, 16) n;
INSERT INTO customers (full_name, phone, birthday)
SELECT n, '00000001' || lpad(i::text, 2, '0'), date '1995-05-14' + i::int * 200 FROM unnest(ARRAY['Lê Thảo My', 'Ngô Hải Phúc', 'Trịnh Cẩm Vân', 'Phan Nhật Minh', 'Đinh Mai Chi', 'Cao Tuấn Kiệt', 'Vũ Hạ An', 'Tô Gia Bảo', 'Lý Minh Thư', 'Đặng Quốc Việt']) WITH ORDINALITY x(n, i);
INSERT INTO rewards (name, kind, points_cost, value) VALUES ('Thêm topping', 'FREE_TOPPING', 50, NULL), ('Phiếu giảm 20.000đ', 'VOUCHER', 200, 20000), ('Một ly Artisan Latte', 'FREE_DRINK', 300, NULL);
INSERT INTO promotions (code, name, kind, value, max_discount, min_order, for_takeaway, starts_at, ends_at, weekdays, time_from, time_to, usage_limit, per_customer_limit, stackable, min_tier_id) VALUES
  (NULL, 'Giờ vàng cà phê', 'PERCENT', 20, 30000, 0, false, now() - interval '30 days', now() + interval '60 days', '{1,2,3,4,5}', '14:00', '16:00', NULL, NULL, false, NULL),
  ('CHAOBAN', 'Chào bạn mới', 'FIXED', 10000, NULL, 80000, true, now() - interval '30 days', now() + interval '60 days', NULL, NULL, NULL, 100, 1, false, NULL),
  ('SINHNHAT', 'Tặng ly sinh nhật', 'FREE_DRINK', NULL, 55000, 0, true, now() - interval '30 days', now() + interval '365 days', NULL, NULL, NULL, NULL, 1, false, (SELECT id FROM membership_tiers WHERE code = 'GOLD')),
  ('COMBOSANG', 'Combo sáng', 'COMBO', NULL, 14000, 0, true, now() + interval '7 days', now() + interval '60 days', NULL, '07:00', '10:00', NULL, NULL, false, NULL),
  ('HETHAN', 'Chương trình cũ', 'PERCENT', 15, NULL, 100000, true, now() - interval '60 days', now() - interval '10 days', NULL, NULL, NULL, NULL, NULL, false, NULL),
  ('MOTLUOT', 'Chỉ một lượt', 'FIXED', 5000, NULL, 0, true, now() - interval '1 day', now() + interval '60 days', NULL, NULL, NULL, 1, NULL, false, NULL),
  ('MUA2TANG1', 'Mua 2 tặng 1', 'BUY_X_GET_Y', NULL, 55000, 100000, true, now() - interval '1 day', now() + interval '60 days', NULL, NULL, NULL, NULL, NULL, false, NULL),
  ('TOPPING', 'Tặng topping', 'FREE_TOPPING', NULL, 12000, 50000, true, now() - interval '1 day', now() + interval '60 days', NULL, NULL, NULL, NULL, NULL, true, NULL),
  ('GIAM10', 'Giảm 10%', 'PERCENT', 10, 50000, 0, true, now() - interval '1 day', now() + interval '60 days', NULL, NULL, NULL, NULL, NULL, true, NULL),
  ('BANH5K', 'Giảm 5.000đ bánh', 'FIXED', 5000, NULL, 0, true, now() - interval '1 day', now() + interval '60 days', NULL, NULL, NULL, NULL, NULL, true, NULL);
INSERT INTO promotion_categories SELECT p.id, c.id FROM promotions p JOIN categories c ON (p.name LIKE 'Giờ vàng%' AND c.name = 'Cà phê') OR (p.code = 'BANH5K' AND c.name LIKE 'Bánh%');

-- Ca két và 20 đơn, mỗi đơn một hoặc hai món; 15 đơn đầu hoàn thành và đã trả.
INSERT INTO cash_shifts (opened_by, opening_cash) SELECT id, 1000000 FROM employees WHERE code = 'NV09';
DO $$
DECLARE n int; oid bigint; iid bigint; tot bigint; v bigint; m text;
BEGIN
  FOR n IN 1..20 LOOP
    INSERT INTO orders (channel, table_id, customer_id, created_by)
    VALUES (CASE WHEN n % 2 = 0 THEN 'TAKEAWAY' ELSE 'DINE_IN' END, CASE WHEN n % 2 = 1 THEN (SELECT id FROM cafe_tables WHERE code = lpad(((n + 1) / 2)::text, 2, '0')) END,
            (SELECT id FROM customers ORDER BY id OFFSET n % 10 LIMIT 1), (SELECT id FROM employees WHERE code = 'NV09')) RETURNING id INTO oid;
    SELECT pv.id INTO v FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE p.sku = (ARRAY['CF01', 'CF03', 'TS01', 'TR01', 'CF02'])[n % 5 + 1] AND pv.name = 'M';
    INSERT INTO order_items (order_id, variant_id, quantity) VALUES (oid, v, 1 + n % 2) RETURNING id INTO iid;
    INSERT INTO order_item_options (order_item_id, option_value_id) SELECT iid, id FROM option_values WHERE name = '50%';
    IF n % 3 = 0 THEN INSERT INTO order_items (order_id, variant_id, quantity) SELECT oid, pv.id, 1 FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE p.sku = 'BA01'; END IF;
    IF n <= 18 THEN UPDATE orders SET status = 'CONFIRMED' WHERE id = oid; END IF;
    IF n <= 17 THEN UPDATE orders SET status = 'PREPARING' WHERE id = oid; END IF;
    IF n <= 15 THEN
      UPDATE orders SET status = 'READY' WHERE id = oid;
      SELECT total INTO tot FROM orders WHERE id = oid;
      m := (ARRAY['CASH', 'BANK_QR', 'CARD'])[n % 3 + 1];
      INSERT INTO payments (order_id, method, amount, tendered, status, cash_shift_id)
      VALUES (oid, m, tot, CASE WHEN m = 'CASH' THEN tot END, 'PAID', CASE WHEN m = 'CASH' THEN (SELECT id FROM cash_shifts LIMIT 1) END);
      UPDATE orders SET status = 'COMPLETED' WHERE id = oid;
    END IF;
  END LOOP;
END $$;

-- Xếp ca hôm nay
SELECT assign_shift(e.id, business_date(), v.s) FROM (VALUES ('NV02', 'S'), ('NV04', 'S'), ('NV05', 'S'), ('NV03', 'C'), ('NV09', 'C'), ('NV06', 'T')) v(c, s) JOIN employees e ON e.code = v.c \g /dev/null
