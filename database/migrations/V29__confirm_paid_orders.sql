-- Payment status is maintained by the existing database trigger.
-- A fully paid pending order is confirmed in the same transaction.
CREATE OR REPLACE FUNCTION payments_after() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  PERFORM refresh_payment_status(NEW.order_id);
  IF NEW.status = 'PAID' THEN
    UPDATE orders SET status = 'CONFIRMED'
    WHERE id = NEW.order_id AND status = 'PENDING' AND payment_status = 'PAID';
  END IF;
  RETURN NULL;
END $$;

GRANT EXECUTE ON FUNCTION payments_after() TO cafe_app;
