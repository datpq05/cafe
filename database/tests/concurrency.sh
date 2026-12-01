#!/bin/sh
# Chạy trong container: 8 kết nối cùng dùng lượt cuối của mã và cùng lấy số gọi.
set -eu
DB="$1"
P="psql -v ON_ERROR_STOP=1 -qtA -U $POSTGRES_USER -d $DB"
$P -o /dev/null <<'SQL'
UPDATE promotions SET usage_limit = 1, used_count = 0 WHERE code = 'MOTLUOT';
DROP TABLE IF EXISTS t_race;
CREATE TABLE t_race AS SELECT n, t_order('DINE_IN') AS order_id FROM generate_series(1, 8) n;
SELECT t_item(order_id, 'CF01', 'M') FROM t_race;
SQL
before=$($P -c "SELECT count(*) FROM orders")
pids=""
for n in 1 2 3 4 5 6 7 8; do
  (
    $P -c "BEGIN; INSERT INTO order_discounts (order_id, kind, promotion_id) SELECT order_id, 'PROMOTION', (SELECT id FROM promotions WHERE code = 'MOTLUOT') FROM t_race WHERE n = $n; SELECT pg_sleep(0.2); COMMIT;" >/dev/null 2>&1 || true
    $P -c "BEGIN; SELECT t_order('TAKEAWAY'); SELECT pg_sleep(0.1); COMMIT;" >/dev/null
  ) &
  pids="$pids $!"
done
for p in $pids; do wait "$p"; done
used=$($P -c "SELECT (SELECT used_count FROM promotions WHERE code = 'MOTLUOT') || '/' || (SELECT count(*) FROM order_discounts d JOIN promotions p ON p.id = d.promotion_id WHERE p.code = 'MOTLUOT')")
[ "$used" = "1/1" ] || { echo "KHÔNG ĐẠT: lượt mã $used"; exit 1; }
made=$($P -c "SELECT count(*) - $before FROM orders")
[ "$made" = "8" ] || { echo "KHÔNG ĐẠT: tạo được $made/8 đơn"; exit 1; }
dup=$($P -c "SELECT count(*) FROM (SELECT 1 FROM orders WHERE queue_number IS NOT NULL GROUP BY business_date, queue_number HAVING count(*) > 1) x")
[ "$dup" = "0" ] || { echo "KHÔNG ĐẠT: trùng số gọi"; exit 1; }
