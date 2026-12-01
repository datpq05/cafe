-- Xếp ca, chấm công, lương, thu chi và quy tắc ca két.
CREATE TABLE shift_templates (
  id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code       text NOT NULL UNIQUE,
  name       text NOT NULL,
  start_time time NOT NULL,
  end_time   time NOT NULL, -- nhỏ hơn giờ bắt đầu nghĩa là qua nửa đêm
  min_staff  jsonb NOT NULL DEFAULT '{}' -- số người tối thiểu theo vị trí
);
INSERT INTO shift_templates (code, name, start_time, end_time) VALUES
  ('S', 'Ca sáng', '06:30', '14:30'), ('C', 'Ca chiều', '14:30', '22:30'), ('T', 'Ca tối', '17:30', '22:30');

CREATE TABLE shift_assignments (
  id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  employee_id  bigint NOT NULL REFERENCES employees,
  template_id  bigint REFERENCES shift_templates,
  work_date    date NOT NULL,
  starts_at    timestamptz NOT NULL,
  ends_at      timestamptz NOT NULL CHECK (ends_at > starts_at),
  status       text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'PUBLISHED', 'CANCELLED')),
  created_by   bigint REFERENCES employees,
  created_at   timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT shift_no_overlap EXCLUDE USING gist
    (employee_id WITH =, tstzrange(starts_at, ends_at) WITH &&) WHERE (status <> 'CANCELLED')
);
CREATE INDEX ON shift_assignments (work_date);

CREATE FUNCTION assign_shift(p_emp bigint, p_date date, p_template text) RETURNS bigint LANGUAGE sql AS $$
  INSERT INTO shift_assignments (employee_id, template_id, work_date, starts_at, ends_at, created_by)
  SELECT p_emp, t.id, p_date, (p_date + t.start_time) AT TIME ZONE 'Asia/Ho_Chi_Minh',
         (p_date + CASE WHEN t.end_time <= t.start_time THEN 1 ELSE 0 END + t.end_time) AT TIME ZONE 'Asia/Ho_Chi_Minh',
         current_employee_id()
  FROM shift_templates t WHERE t.code = p_template
  RETURNING id
$$;

CREATE TABLE shift_swap_requests (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  assignment_id bigint NOT NULL REFERENCES shift_assignments,
  requested_by  bigint NOT NULL REFERENCES employees,
  swap_with     bigint NOT NULL REFERENCES employees,
  status        text NOT NULL DEFAULT 'REQUESTED' CHECK (status IN ('REQUESTED', 'ACCEPTED', 'APPROVED', 'REJECTED', 'CANCELLED')),
  decided_by    bigint REFERENCES employees,
  created_at    timestamptz NOT NULL DEFAULT now(),
  CHECK (requested_by <> swap_with),
  CHECK (status <> 'APPROVED' OR decided_by IS NOT NULL)
);

-- Duyệt đổi ca thì chuyển ca; trùng giờ sẽ bị ràng buộc của bảng ca từ chối.
CREATE FUNCTION swap_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.status <> 'REQUESTED' THEN PERFORM fail('SWAP_INVALID', 'yêu cầu mới phải ở trạng thái chờ'); END IF;
    IF NOT EXISTS (SELECT 1 FROM shift_assignments WHERE id = NEW.assignment_id AND employee_id = NEW.requested_by AND status <> 'CANCELLED') THEN
      PERFORM fail('SWAP_INVALID', 'ca không thuộc người yêu cầu');
    END IF;
    RETURN NEW;
  END IF;
  IF OLD.status IN ('APPROVED', 'REJECTED', 'CANCELLED') THEN PERFORM fail('SWAP_INVALID', 'yêu cầu đã kết thúc'); END IF;
  IF NEW.status = 'APPROVED' THEN
    IF OLD.status <> 'ACCEPTED' THEN PERFORM fail('SWAP_INVALID', 'người nhận ca chưa đồng ý'); END IF;
    PERFORM require_permission(NEW.decided_by, 'SHIFT_MANAGE');
    UPDATE shift_assignments SET employee_id = NEW.swap_with WHERE id = NEW.assignment_id;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE ON shift_swap_requests FOR EACH ROW EXECUTE FUNCTION swap_guard();

CREATE TABLE leave_requests (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  employee_id bigint NOT NULL REFERENCES employees,
  from_date   date NOT NULL,
  to_date     date NOT NULL CHECK (to_date >= from_date),
  kind        text NOT NULL CHECK (kind IN ('PAID', 'UNPAID', 'SICK')),
  reason      text,
  status      text NOT NULL DEFAULT 'REQUESTED' CHECK (status IN ('REQUESTED', 'APPROVED', 'REJECTED')),
  decided_by  bigint REFERENCES employees,
  created_at  timestamptz NOT NULL DEFAULT now(),
  CHECK (status = 'REQUESTED' OR decided_by IS NOT NULL)
);

CREATE TABLE attendances (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  employee_id   bigint NOT NULL REFERENCES employees,
  assignment_id bigint UNIQUE REFERENCES shift_assignments,
  work_date     date NOT NULL DEFAULT business_date(),
  check_in      timestamptz NOT NULL,
  check_out     timestamptz CHECK (check_out > check_in),
  worked_minutes int GENERATED ALWAYS AS ((extract(epoch FROM check_out - check_in) / 60)::int) STORED,
  overtime_minutes int NOT NULL DEFAULT 0 CHECK (overtime_minutes >= 0),
  overtime_approved_by bigint REFERENCES employees,
  method        text NOT NULL CHECK (method IN ('POS', 'PHONE', 'MANUAL')),
  edit_reason   text,
  status        text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'APPROVED')),
  approved_by   bigint REFERENCES employees,
  created_at    timestamptz NOT NULL DEFAULT now(),
  CHECK (overtime_minutes = 0 OR overtime_approved_by IS NOT NULL),
  CHECK ((status = 'APPROVED') = (approved_by IS NOT NULL)),
  CHECK (status = 'OPEN' OR check_out IS NOT NULL),
  CONSTRAINT attendance_no_overlap EXCLUDE USING gist
    (employee_id WITH =, tstzrange(check_in, coalesce(check_out, 'infinity')) WITH &&)
);
CREATE INDEX ON attendances (work_date);

CREATE FUNCTION attendance_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN PERFORM fail('ATTENDANCE_LOCKED', 'không xóa chấm công'); END IF;
  IF TG_OP = 'UPDATE' THEN
    IF OLD.status = 'APPROVED' THEN PERFORM fail('ATTENDANCE_LOCKED', 'công đã duyệt'); END IF;
    IF (NEW.check_in <> OLD.check_in OR (OLD.check_out IS NOT NULL AND NEW.check_out IS DISTINCT FROM OLD.check_out))
       AND (btrim(coalesce(NEW.edit_reason, '')) = '' OR NOT coalesce(has_permission(current_employee_id(), 'SHIFT_MANAGE'), false)) THEN
      PERFORM fail('ATTENDANCE_EDIT', 'sửa giờ cần lý do và quyền SHIFT_MANAGE');
    END IF;
    IF NEW.status = 'APPROVED' THEN PERFORM require_permission(NEW.approved_by, 'SHIFT_MANAGE'); END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE UPDATE OR DELETE ON attendances FOR EACH ROW EXECUTE FUNCTION attendance_guard();

CREATE TABLE compensations (
  id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  employee_id    bigint NOT NULL REFERENCES employees,
  valid_from     date NOT NULL,
  valid_to       date,
  pay_type       text NOT NULL CHECK (pay_type IN ('MONTHLY', 'HOURLY', 'PER_SHIFT')),
  amount         bigint NOT NULL CHECK (amount > 0),
  standard_days  int CHECK (standard_days BETWEEN 1 AND 31),
  allowance      bigint NOT NULL DEFAULT 0 CHECK (allowance >= 0),
  CHECK (valid_to >= valid_from),
  CHECK (pay_type <> 'MONTHLY' OR standard_days IS NOT NULL),
  CONSTRAINT compensation_no_overlap EXCLUDE USING gist
    (employee_id WITH =, daterange(valid_from, valid_to, '[]') WITH &&)
);

CREATE TABLE payroll_periods (
  id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  period_month date NOT NULL UNIQUE CHECK (extract(day FROM period_month) = 1),
  status       text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'FINALIZED', 'PAID')),
  finalized_by bigint REFERENCES employees,
  finalized_at timestamptz,
  paid_at      timestamptz,
  CHECK (status = 'DRAFT' OR finalized_by IS NOT NULL),
  CHECK ((status = 'PAID') = (paid_at IS NOT NULL))
);

CREATE TABLE payslips (
  id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  period_id        bigint NOT NULL REFERENCES payroll_periods,
  employee_id      bigint NOT NULL REFERENCES employees,
  worked_days      numeric(5,2) NOT NULL DEFAULT 0 CHECK (worked_days >= 0),
  worked_hours     numeric(7,2) NOT NULL DEFAULT 0 CHECK (worked_hours >= 0),
  base_pay         bigint NOT NULL CHECK (base_pay >= 0),
  overtime_pay     bigint NOT NULL DEFAULT 0 CHECK (overtime_pay >= 0),
  allowance        bigint NOT NULL DEFAULT 0 CHECK (allowance >= 0),
  bonus            bigint NOT NULL DEFAULT 0 CHECK (bonus >= 0),
  short_time       bigint NOT NULL DEFAULT 0 CHECK (short_time >= 0), -- phần giờ không làm, không phải tiền phạt
  insurance        bigint NOT NULL DEFAULT 0 CHECK (insurance >= 0),
  income_tax       bigint NOT NULL DEFAULT 0 CHECK (income_tax >= 0),
  advance          bigint NOT NULL DEFAULT 0 CHECK (advance >= 0),
  employer_insurance bigint NOT NULL DEFAULT 0 CHECK (employer_insurance >= 0),
  gross_pay        bigint GENERATED ALWAYS AS (base_pay + overtime_pay + allowance + bonus) STORED,
  net_pay          bigint GENERATED ALWAYS AS
                   (base_pay + overtime_pay + allowance + bonus - short_time - insurance - income_tax - advance) STORED,
  confirmed_at     timestamptz,
  UNIQUE (period_id, employee_id),
  CHECK (net_pay >= 0)
);

CREATE FUNCTION payroll_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE st text;
BEGIN
  IF TG_TABLE_NAME = 'payroll_periods' THEN
    IF TG_OP = 'INSERT' THEN
      IF NEW.status <> 'DRAFT' THEN PERFORM fail('PAYROLL_LOCKED', 'kỳ lương mới phải là nháp'); END IF;
      RETURN NEW;
    END IF;
    IF TG_OP = 'DELETE' THEN
      IF OLD.status <> 'DRAFT' THEN PERFORM fail('PAYROLL_LOCKED', 'kỳ lương đã chốt'); END IF;
      RETURN OLD;
    END IF;
    IF OLD.status = 'PAID' THEN PERFORM fail('PAYROLL_LOCKED', 'kỳ lương đã trả'); END IF;
    IF OLD.status = 'FINALIZED' AND (NEW.status <> 'PAID' OR NEW.period_month <> OLD.period_month) THEN
      PERFORM fail('PAYROLL_LOCKED', 'kỳ lương đã chốt');
    END IF;
    IF OLD.status = 'DRAFT' AND NEW.status = 'PAID' THEN PERFORM fail('PAYROLL_LOCKED', 'phải chốt trước khi trả'); END IF;
    IF OLD.status = 'DRAFT' AND NEW.status = 'FINALIZED' THEN
      PERFORM require_permission(NEW.finalized_by, 'PAYROLL_FINALIZE');
      NEW.finalized_at := now();
    END IF;
    RETURN NEW;
  END IF;
  SELECT status INTO st FROM payroll_periods
  WHERE id = CASE WHEN TG_OP = 'DELETE' THEN OLD.period_id ELSE NEW.period_id END FOR SHARE;
  IF st <> 'DRAFT' THEN PERFORM fail('PAYROLL_LOCKED', 'kỳ lương đã chốt'); END IF;
  IF TG_OP = 'UPDATE' AND NEW.period_id <> OLD.period_id THEN PERFORM fail('PAYROLL_LOCKED', 'không chuyển kỳ'); END IF;
  IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE OR DELETE ON payroll_periods FOR EACH ROW EXECUTE FUNCTION payroll_guard();
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE OR DELETE ON payslips FOR EACH ROW EXECUTE FUNCTION payroll_guard();

CREATE TABLE expense_categories (
  id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code      text NOT NULL UNIQUE,
  name      text NOT NULL,
  -- OPERATING vào lãi lỗ; các nhóm khác đã được tính ở nơi khác hoặc không phải chi phí
  report_group text NOT NULL CHECK (report_group IN ('OPERATING', 'PURCHASE', 'PAYROLL', 'OTHER_INCOME', 'TRANSFER'))
);
INSERT INTO expense_categories (code, name, report_group) VALUES
  ('RENT', 'Mặt bằng', 'OPERATING'), ('UTILITIES', 'Điện, nước, mạng', 'OPERATING'),
  ('MARKETING', 'Quảng cáo', 'OPERATING'), ('REPAIR', 'Sửa chữa', 'OPERATING'), ('OTHER', 'Chi khác', 'OPERATING'),
  ('PURCHASE', 'Trả nhà cung cấp', 'PURCHASE'), ('PAYROLL', 'Trả lương', 'PAYROLL'),
  ('ADVANCE', 'Tạm ứng lương', 'PAYROLL'), ('OTHER_INCOME', 'Thu khác', 'OTHER_INCOME'), ('TRANSFER', 'Chuyển quỹ', 'TRANSFER');

CREATE SEQUENCE cash_transaction_seq START 1001;

CREATE TABLE cash_transactions (
  id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code          text NOT NULL UNIQUE DEFAULT 'TC-' || nextval('cash_transaction_seq'),
  fund          text NOT NULL CHECK (fund IN ('CASH', 'BANK')),
  direction     text NOT NULL CHECK (direction IN ('IN', 'OUT')),
  category_id   bigint NOT NULL REFERENCES expense_categories,
  amount        bigint NOT NULL CHECK (amount > 0),
  business_date date NOT NULL DEFAULT business_date(),
  cash_shift_id bigint REFERENCES cash_shifts, -- có khi lấy tiền từ két quầy
  supplier_id   bigint REFERENCES suppliers,
  employee_id   bigint REFERENCES employees, -- người nhận lương, tạm ứng
  reverses_id   bigint UNIQUE REFERENCES cash_transactions, -- phiếu bị đảo
  note          text NOT NULL CHECK (btrim(note) <> ''),
  attachment_url text,
  created_by    bigint NOT NULL REFERENCES employees,
  created_at    timestamptz NOT NULL DEFAULT now(),
  CHECK (cash_shift_id IS NULL OR fund = 'CASH')
);
CREATE INDEX ON cash_transactions (business_date);
CREATE TRIGGER t_append_only BEFORE UPDATE OR DELETE ON cash_transactions FOR EACH ROW EXECUTE FUNCTION forbid_change();

CREATE FUNCTION cash_transaction_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE o cash_transactions; grp text;
BEGIN
  IF NEW.cash_shift_id IS NOT NULL THEN PERFORM require_open_shift(NEW.cash_shift_id); END IF;
  SELECT report_group INTO grp FROM expense_categories WHERE id = NEW.category_id;
  IF grp = 'PURCHASE' AND NEW.supplier_id IS NULL THEN PERFORM fail('CASH_INVALID', 'trả nhà cung cấp phải ghi nhà cung cấp'); END IF;
  IF grp = 'PAYROLL' AND NEW.employee_id IS NULL THEN PERFORM fail('CASH_INVALID', 'chi lương phải ghi nhân viên'); END IF;
  IF NEW.reverses_id IS NOT NULL THEN
    SELECT * INTO o FROM cash_transactions WHERE id = NEW.reverses_id;
    IF o.amount <> NEW.amount OR o.fund <> NEW.fund OR o.category_id <> NEW.category_id OR o.direction = NEW.direction
       OR o.supplier_id IS DISTINCT FROM NEW.supplier_id OR o.employee_id IS DISTINCT FROM NEW.employee_id
       OR o.reverses_id IS NOT NULL THEN
      PERFORM fail('CASH_INVALID', 'phiếu đảo phải ngược chiều và cùng nội dung với phiếu gốc');
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT ON cash_transactions FOR EACH ROW EXECUTE FUNCTION cash_transaction_guard();

-- Khóa chia sẻ để không chốt ca trong lúc đang ghi tiền vào ca.
CREATE FUNCTION require_open_shift(p_shift bigint) RETURNS void LANGUAGE plpgsql AS $$
DECLARE st text;
BEGIN
  SELECT status INTO st FROM cash_shifts WHERE id = p_shift FOR SHARE;
  IF st IS DISTINCT FROM 'OPEN' THEN PERFORM fail('CASH_SHIFT_CLOSED', 'ca két không mở'); END IF;
END $$;

-- SECURITY DEFINER: phải cộng cả phiếu chi lương mà người chốt ca không được xem.
CREATE FUNCTION expected_cash(p_shift bigint) RETURNS bigint LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp AS $$
  SELECT s.opening_cash
    + coalesce((SELECT sum(amount) FROM payments WHERE cash_shift_id = s.id AND method = 'CASH' AND status IN ('PAID', 'REFUNDED')), 0)
    - coalesce((SELECT sum(amount) FROM payment_refunds WHERE cash_shift_id = s.id), 0)
    + coalesce((SELECT sum(CASE direction WHEN 'IN' THEN amount ELSE -amount END) FROM cash_transactions WHERE cash_shift_id = s.id), 0)
  FROM cash_shifts s WHERE s.id = p_shift
$$;

CREATE FUNCTION cash_shift_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN PERFORM fail('CASH_SHIFT_LOCKED', 'không xóa ca két'); END IF;
  IF TG_OP = 'INSERT' THEN
    IF NEW.status <> 'OPEN' THEN PERFORM fail('CASH_SHIFT_LOCKED', 'ca mới phải đang mở'); END IF;
    PERFORM require_permission(NEW.opened_by, 'CASH_SHIFT');
    NEW.expected_cash := NULL;
    RETURN NEW;
  END IF;
  IF (NEW.opening_cash, NEW.opened_by, NEW.opened_at, NEW.register) IS DISTINCT FROM (OLD.opening_cash, OLD.opened_by, OLD.opened_at, OLD.register) THEN
    PERFORM fail('CASH_SHIFT_LOCKED', 'không sửa thông tin mở ca');
  END IF;
  IF OLD.status = 'OPEN' AND NEW.status = 'CLOSED' THEN
    IF EXISTS (SELECT 1 FROM payments WHERE cash_shift_id = OLD.id AND status = 'PENDING') THEN
      PERFORM fail('CASH_SHIFT_PENDING', 'còn giao dịch chờ');
    END IF;
    NEW.expected_cash := expected_cash(OLD.id);
    NEW.closed_at := coalesce(NEW.closed_at, now());
    IF NEW.counted_cash IS NULL OR NEW.closed_by IS NULL THEN PERFORM fail('CASH_COUNT_REQUIRED', 'phải đếm tiền và ghi người chốt'); END IF;
    IF abs(NEW.counted_cash - NEW.expected_cash) >= setting_int('cash.reason_threshold') AND btrim(coalesce(NEW.reason, '')) = '' THEN
      PERFORM fail('CASH_REASON_REQUIRED', 'lệch két phải ghi lý do');
    END IF;
  ELSIF OLD.status = 'CLOSED' AND NEW.status = 'APPROVED' THEN
    IF (NEW.expected_cash, NEW.counted_cash, NEW.reason, NEW.closed_by, NEW.closed_at, NEW.left_for_next, NEW.handed_to)
       IS DISTINCT FROM (OLD.expected_cash, OLD.counted_cash, OLD.reason, OLD.closed_by, OLD.closed_at, OLD.left_for_next, OLD.handed_to) THEN
      PERFORM fail('CASH_SHIFT_LOCKED', 'ca đã chốt');
    END IF;
    PERFORM require_permission(NEW.approved_by, 'CASH_APPROVE');
    NEW.approved_at := now();
  ELSE
    PERFORM fail('CASH_SHIFT_LOCKED', 'không sửa ca két ở trạng thái này');
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER t_guard BEFORE INSERT OR UPDATE OR DELETE ON cash_shifts FOR EACH ROW EXECUTE FUNCTION cash_shift_guard();
