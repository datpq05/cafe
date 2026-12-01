-- Tổng số dư quỹ CASH và BANK chạy SECURITY DEFINER để không bị ẩn dòng lương/tạm ứng qua RLS,
-- vẫn kiểm tra quyền REPORT_VIEW và chỉ trả tổng cộng gộp theo từng quỹ.
CREATE OR REPLACE FUNCTION fund_balances()
RETURNS TABLE (
  fund         text,
  sales_in     bigint,
  sales_refund bigint,
  cash_in      bigint,
  cash_out     bigint,
  balance      bigint
)
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
BEGIN
  IF NOT has_permission(current_employee_id(), 'REPORT_VIEW') THEN
    PERFORM fail('FORBIDDEN', 'REPORT_VIEW');
  END IF;

  RETURN QUERY
  WITH funds(fund) AS (
    VALUES ('CASH'), ('BANK')
  ),
  p AS (
    SELECT CASE WHEN method = 'CASH' THEN 'CASH' ELSE 'BANK' END AS fund,
           coalesce(sum(amount), 0)::bigint AS sales_in
    FROM payments
    WHERE status IN ('PAID', 'REFUNDED')
    GROUP BY 1
  ),
  r AS (
    SELECT CASE WHEN method = 'CASH' THEN 'CASH' ELSE 'BANK' END AS fund,
           coalesce(sum(amount), 0)::bigint AS sales_refund
    FROM payment_refunds
    GROUP BY 1
  ),
  t AS (
    SELECT ct.fund,
           coalesce(sum(ct.amount) FILTER (WHERE ct.direction = 'IN'), 0)::bigint AS cash_in,
           coalesce(sum(ct.amount) FILTER (WHERE ct.direction = 'OUT'), 0)::bigint AS cash_out
    FROM cash_transactions ct
    GROUP BY 1
  )
  SELECT f.fund,
         coalesce(p.sales_in, 0)::bigint AS sales_in,
         coalesce(r.sales_refund, 0)::bigint AS sales_refund,
         coalesce(t.cash_in, 0)::bigint AS cash_in,
         coalesce(t.cash_out, 0)::bigint AS cash_out,
         (coalesce(p.sales_in, 0) - coalesce(r.sales_refund, 0)
          + coalesce(t.cash_in, 0) - coalesce(t.cash_out, 0))::bigint AS balance
  FROM funds f
  LEFT JOIN p ON p.fund = f.fund
  LEFT JOIN r ON r.fund = f.fund
  LEFT JOIN t ON t.fund = f.fund
  ORDER BY f.fund DESC;
END $$;

REVOKE ALL ON FUNCTION fund_balances() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fund_balances() TO cafe_app;
