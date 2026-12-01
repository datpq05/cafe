-- Số liệu báo cáo, luôn tính từ chứng từ gốc.
CREATE VIEW v_order_revenue AS
SELECT o.id AS order_id, o.business_date, o.channel, o.subtotal, o.discount_amount + o.points_discount AS discount,
       o.total, coalesce(r.refunded, 0)::bigint AS refunded, (o.total - coalesce(r.refunded, 0))::bigint AS net_revenue,
       coalesce(c.cost, 0)::bigint AS cost
FROM orders o
LEFT JOIN (SELECT p.order_id, sum(f.amount) AS refunded FROM payment_refunds f JOIN payments p ON p.id = f.payment_id GROUP BY 1) r ON r.order_id = o.id
LEFT JOIN (SELECT order_id, sum(cost_amount) AS cost FROM order_items GROUP BY 1) c ON c.order_id = o.id
WHERE o.payment_status IN ('PAID', 'REFUNDED');

CREATE VIEW v_daily_sales AS
SELECT business_date, count(*) AS orders,
       count(*) FILTER (WHERE channel = 'DINE_IN') AS dine_in_orders, count(*) FILTER (WHERE channel = 'TAKEAWAY') AS takeaway_orders,
       sum(subtotal)::bigint AS gross_sales, sum(discount)::bigint AS discounts, sum(refunded)::bigint AS refunds,
       sum(net_revenue)::bigint AS net_revenue, sum(cost)::bigint AS cost, (sum(net_revenue) - sum(cost))::bigint AS gross_profit
FROM v_order_revenue GROUP BY business_date;

CREATE VIEW v_hourly_orders AS
SELECT business_date, extract(hour FROM created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::int AS hour, count(*) AS orders
FROM orders WHERE status <> 'CANCELLED' GROUP BY 1, 2;

CREATE VIEW v_payment_methods AS
SELECT o.business_date, p.method, sum(p.amount)::bigint AS amount, count(*) AS payments
FROM payments p JOIN orders o ON o.id = p.order_id WHERE p.status IN ('PAID', 'REFUNDED') GROUP BY 1, 2;

-- Doanh thu món là giá niêm yết, trước giảm giá toàn đơn và hoàn tiền.
CREATE VIEW v_product_performance AS
SELECT o.business_date, pr.id AS product_id, pr.name, c.name AS category, sum(i.quantity)::bigint AS quantity,
       sum(i.line_total)::bigint AS gross_sales, coalesce(sum(i.cost_amount), 0)::bigint AS cost,
       (sum(i.line_total) - coalesce(sum(i.cost_amount), 0))::bigint AS margin
FROM order_items i JOIN orders o ON o.id = i.order_id JOIN product_variants v ON v.id = i.variant_id
JOIN products pr ON pr.id = v.product_id JOIN categories c ON c.id = pr.category_id
WHERE o.payment_status IN ('PAID', 'REFUNDED') AND i.kitchen_status <> 'CANCELLED'
GROUP BY 1, 2, 3, 4;

CREATE VIEW v_stock_status AS
SELECT g.*, CASE WHEN on_hand > 0 AND stock_value > 0 THEN round(stock_value / on_hand, 4) ELSE last_unit_cost END AS unit_cost,
       x.next_expiry,
       CASE WHEN on_hand < 0 THEN 'NEGATIVE' WHEN on_hand < min_stock THEN 'LOW'
            WHEN x.next_expiry <= business_date() + 7 THEN 'EXPIRING' ELSE 'OK' END AS stock_state
FROM ingredients g
LEFT JOIN (SELECT l.ingredient_id, min(l.expires_on) AS next_expiry FROM stock_document_lines l
           JOIN stock_documents d ON d.id = l.document_id
           WHERE d.kind = 'RECEIPT' AND d.status = 'POSTED' AND l.expires_on >= business_date() GROUP BY 1) x ON x.ingredient_id = g.id;

CREATE VIEW v_recipe_cost AS
SELECT v.id AS variant_id, p.name AS product, v.name AS variant, ch.channel, v.price,
       coalesce(round(sum(r.quantity * s.unit_cost)), 0)::bigint AS cost
FROM product_variants v JOIN products p ON p.id = v.product_id
CROSS JOIN (VALUES ('DINE_IN'), ('TAKEAWAY')) ch(channel)
LEFT JOIN recipe_items r ON r.variant_id = v.id AND r.applies_to IN ('ALL', ch.channel)
LEFT JOIN v_stock_status s ON s.id = r.ingredient_id
GROUP BY 1, 2, 3, 4, 5;

-- Món còn pha được hay không theo tồn kho; backend dùng cho tự báo hết.
CREATE VIEW v_variant_availability AS
SELECT v.id AS variant_id, v.product_id, ch.channel,
       p.status = 'ACTIVE' AND v.is_active AND (NOT p.auto_sold_out OR NOT EXISTS (
         SELECT 1 FROM recipe_items r JOIN ingredients g ON g.id = r.ingredient_id
         WHERE r.variant_id = v.id AND r.applies_to IN ('ALL', ch.channel) AND g.on_hand < r.quantity)) AS available
FROM product_variants v JOIN products p ON p.id = v.product_id CROSS JOIN (VALUES ('DINE_IN'), ('TAKEAWAY')) ch(channel);

CREATE VIEW v_supplier_debt AS
SELECT s.id, s.name, (coalesce(d.receipts, 0) - coalesce(d.returns, 0) - coalesce(t.paid, 0))::bigint AS debt, d.next_due
FROM suppliers s
LEFT JOIN (SELECT supplier_id, sum(total_amount) FILTER (WHERE kind = 'RECEIPT') AS receipts,
                  sum(total_amount) FILTER (WHERE kind = 'RETURN') AS returns, min(due_on) FILTER (WHERE kind = 'RECEIPT') AS next_due
           FROM stock_documents WHERE status = 'POSTED' GROUP BY 1) d ON d.supplier_id = s.id
LEFT JOIN (SELECT supplier_id, sum(CASE direction WHEN 'OUT' THEN amount ELSE -amount END) AS paid
           FROM cash_transactions WHERE supplier_id IS NOT NULL GROUP BY 1) t ON t.supplier_id = s.id;

CREATE VIEW v_table_status AS
SELECT t.id, t.code, a.name AS area, t.seats, o.order_count, o.open_total, o.since,
       CASE WHEN o.order_count > 0 THEN 'OCCUPIED' WHEN t.is_dirty THEN 'CLEANING'
            WHEN EXISTS (SELECT 1 FROM table_reservations r WHERE r.table_id = t.id AND r.status = 'BOOKED'
                         AND now() BETWEEN r.starts_at - interval '2 hours' AND r.ends_at) THEN 'RESERVED'
            ELSE 'AVAILABLE' END AS state
FROM cafe_tables t JOIN areas a ON a.id = t.area_id
LEFT JOIN (SELECT table_id, count(*) AS order_count, sum(total)::bigint AS open_total, min(created_at) AS since
           FROM orders WHERE status NOT IN ('COMPLETED', 'CANCELLED') GROUP BY 1) o ON o.table_id = t.id
WHERE t.is_active;

CREATE VIEW v_kitchen_queue AS
SELECT i.id, o.code, o.channel, t.code AS table_code, o.queue_number, i.product_name, i.variant_name, i.quantity, i.station,
       i.kitchen_status, i.note, i.created_at, now() - i.created_at > make_interval(mins => setting_int('order.prep_minutes')::int) AS overdue,
       (SELECT string_agg(x.name, ', ' ORDER BY x.id) FROM order_item_options x WHERE x.order_item_id = i.id) AS options
FROM order_items i JOIN orders o ON o.id = i.order_id LEFT JOIN cafe_tables t ON t.id = o.table_id
WHERE o.status IN ('CONFIRMED', 'PREPARING', 'READY') AND i.kitchen_status IN ('QUEUED', 'PREPARING', 'READY');

CREATE VIEW v_product_rating AS
SELECT product_id, round(avg(rating), 1) AS rating, count(*) AS reviews FROM product_reviews GROUP BY 1;

-- Lãi lỗ tháng. Chi phí lương lấy từ bảng lương, không lấy từ phiếu chi để tránh tính hai lần.
CREATE VIEW v_profit_monthly AS
WITH m AS (
  SELECT date_trunc('month', business_date)::date AS month, sum(net_revenue) AS revenue, sum(cost) AS cogs FROM v_daily_sales GROUP BY 1
), p AS (
  SELECT pp.period_month AS month, sum(s.gross_pay - s.short_time + s.employer_insurance) AS payroll
  FROM payslips s JOIN payroll_periods pp ON pp.id = s.period_id WHERE pp.status <> 'DRAFT' GROUP BY 1
), e AS (
  SELECT date_trunc('month', t.business_date)::date AS month,
         sum(CASE t.direction WHEN 'OUT' THEN t.amount ELSE -t.amount END) FILTER (WHERE c.report_group = 'OPERATING') AS operating,
         sum(CASE t.direction WHEN 'IN' THEN t.amount ELSE -t.amount END) FILTER (WHERE c.report_group = 'OTHER_INCOME') AS other_income
  FROM cash_transactions t JOIN expense_categories c ON c.id = t.category_id GROUP BY 1
), w AS (
  SELECT date_trunc('month', business_date(created_at))::date AS month, -sum(value) AS shrinkage
  FROM stock_movements WHERE kind IN ('WASTE', 'COUNT', 'ADJUSTMENT') GROUP BY 1
), k AS (SELECT month FROM m UNION SELECT month FROM p UNION SELECT month FROM e UNION SELECT month FROM w)
SELECT k.month, coalesce(m.revenue, 0)::bigint AS revenue, coalesce(m.cogs, 0)::bigint AS cogs, coalesce(p.payroll, 0)::bigint AS payroll,
       coalesce(e.operating, 0)::bigint AS operating, coalesce(w.shrinkage, 0)::bigint AS shrinkage, coalesce(e.other_income, 0)::bigint AS other_income,
       (coalesce(m.revenue, 0) - coalesce(m.cogs, 0) - coalesce(p.payroll, 0) - coalesce(e.operating, 0) - coalesce(w.shrinkage, 0) + coalesce(e.other_income, 0))::bigint AS profit_before_tax
FROM k LEFT JOIN m USING (month) LEFT JOIN p USING (month) LEFT JOIN e USING (month) LEFT JOIN w USING (month);
