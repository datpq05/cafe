-- HR: đổi mật khẩu bắt buộc, chi tiết chấm công, chặn sửa ca đã chấm công / đang nghỉ phép.

ALTER TABLE employees
  ADD COLUMN must_change_password boolean NOT NULL DEFAULT false;

ALTER TABLE attendances
  ADD COLUMN missing_minutes int NOT NULL DEFAULT 0 CHECK (missing_minutes >= 0),
  ADD COLUMN outside_shift boolean NOT NULL DEFAULT false,
  ADD COLUMN ip inet;

CREATE FUNCTION shift_assignment_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'UPDATE' THEN
    IF EXISTS (SELECT 1 FROM attendances WHERE assignment_id = OLD.id)
       AND (NEW.employee_id IS DISTINCT FROM OLD.employee_id
         OR NEW.starts_at IS DISTINCT FROM OLD.starts_at
         OR NEW.ends_at IS DISTINCT FROM OLD.ends_at
         OR NEW.status = 'CANCELLED') THEN
      PERFORM fail('SHIFT_ATTENDED', 'không sửa hoặc hủy ca đã chấm công');
    END IF;
  END IF;

  IF NEW.status <> 'CANCELLED' THEN
    IF EXISTS (
      SELECT 1 FROM leave_requests
      WHERE employee_id = NEW.employee_id
        AND status = 'APPROVED'
        AND NEW.work_date BETWEEN from_date AND to_date
    ) THEN
      PERFORM fail('ON_LEAVE', 'nhân viên đã được duyệt nghỉ phép ngày ' || NEW.work_date);
    END IF;
  END IF;

  RETURN NEW;
END $$;

CREATE TRIGGER t_shift_assignment_guard
  BEFORE INSERT OR UPDATE ON shift_assignments
  FOR EACH ROW EXECUTE FUNCTION shift_assignment_guard();

INSERT INTO settings (key, value, description) VALUES
  ('attendance.allowed_ips', '[]', 'Danh sách IP Wi-Fi quán cho phép chấm công; rỗng thì bỏ qua'),
  ('attendance.early_minutes', '60', 'Số phút trước giờ bắt đầu ca được gắn ca khi chấm vào')
ON CONFLICT (key) DO NOTHING;

GRANT EXECUTE ON FUNCTION shift_assignment_guard() TO cafe_app;
