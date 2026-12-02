CREATE FUNCTION log_customer_self_service(p_customer_id bigint, p_action text, p_ip text)
RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, pg_temp AS $$
BEGIN
  IF p_action IS NULL OR p_action NOT IN ('CUSTOMER_SELF_REGISTERED', 'CUSTOMER_ACTIVATED', 'CUSTOMER_PASSWORD_RESET') THEN
    RAISE EXCEPTION 'Invalid customer self-service audit action';
  END IF;

  INSERT INTO audit_log (customer_id, action, module, record_id, old_value, new_value, ip)
  VALUES (p_customer_id, p_action, 'customers', p_customer_id::text, NULL, NULL, nullif(p_ip, '')::inet);
END $$;

REVOKE ALL ON FUNCTION log_customer_self_service(bigint, text, text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION log_customer_self_service(bigint, text, text) TO cafe_app;
