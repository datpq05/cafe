\o /dev/null
BEGIN;
DO $$
DECLARE dine_id bigint; take_id bigint;
BEGIN
  INSERT INTO orders (channel, source) VALUES ('DINE_IN', 'WEB') RETURNING id INTO dine_id;
  INSERT INTO orders (channel, source) VALUES ('TAKEAWAY', 'WEB') RETURNING id INTO take_id;
  PERFORM t_ok('đơn tại quán không cần bàn', (SELECT table_id IS NULL FROM orders WHERE id = dine_id));
  PERFORM t_ok('đơn tại quán có số gọi', (SELECT queue_number IS NOT NULL FROM orders WHERE id = dine_id));
  PERFORM t_ok('đơn mang đi có số gọi khác', (SELECT a.queue_number <> b.queue_number
    FROM orders a, orders b WHERE a.id = dine_id AND b.id = take_id));
END $$;
ROLLBACK;
