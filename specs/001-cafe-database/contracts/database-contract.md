# Hợp đồng giữa backend và database

1. Đăng nhập bằng tài khoản được cấp vai trò `cafe_app`. Không dùng tài khoản sở hữu bảng cho ứng dụng.
2. Đầu mỗi transaction, khai báo người thao tác. Thiếu bước này thì nhật ký không có người làm và dữ liệu
   lương không đọc được:

   ```sql
   SELECT set_config('app.employee_id', '<id>', true), set_config('app.ip', '<ip>', true);
   ```

3. Backend chịu trách nhiệm xác thực đăng nhập và kiểm tra PIN trước khi ghi `approved_by`. Database chỉ
   kiểm tra người duyệt có quyền, không biết PIN đã nhập đúng hay chưa.
4. Không ghi các cột do hệ thống tính: tổng đơn, `payment_status`, điểm, tồn kho, `expected_cash`.
5. Lỗi nghiệp vụ có SQLSTATE `P0001` và thông điệp `MÃ_LỖI: diễn giải`. Backend ánh xạ theo mã.
6. Thêm món: ghi `order_items` với `order_id`, `variant_id`, `quantity`; giá và tên lấy từ thực đơn.
7. Ưu đãi `BUY_X_GET_Y`, `FREE_*`, `COMBO`: backend tính và gửi `amount`; database chặn trên bằng giá trị món
   áp dụng và `max_discount`. `PERCENT` và `FIXED` do database tính.
8. Gộp đơn: chuyển `order_items.order_id` sang đơn nhận rồi hủy đơn rỗng. Chưa hỗ trợ khi đơn đã thu tiền.
9. Công thức tính lương, thuế và bảo hiểm thuộc backend, dùng tỷ lệ trong `settings`.

## V11: nền tảng đơn hàng

10. Khóa đăng nhập và PIN nằm ở `employees`: `failed_logins`, `login_locked_until`, `last_failed_login_at`,
    `failed_pins`, `pin_locked_until`. Tên đăng nhập không tồn tại đếm ở `unknown_login_attempts` theo
    `username_key` (SHA-256 dạng hex, 64 ký tự) để phản hồi giống tài khoản thật. Hàm `next_login_attempt(...)`
    cho cả hai loại cùng một quy tắc: sai lần thứ 5 khóa 5 phút; không sai trong 24 giờ hoặc đã hết khóa thì đếm
    lại từ 1; đang khóa thì giữ nguyên bộ đếm. Các cột này không vào `audit_log`, cùng với `guest_token`.
11. Khách đã đăng nhập khai báo như nhân viên: `set_config('app.customer_id', '<id>', true)`.
    `current_customer_id()` đọc giá trị đó. `audit_log.customer_id` và `order_status_history.changed_by_customer`
    ghi người khách thực hiện.
12. `orders.guest_token` (uuid, duy nhất, tự sinh) là mã theo dõi của khách; không ghi nhật ký, không trả cho
    người khác. Mã sai và mã của đơn không hợp lệ phải trả cùng một lỗi 404.
13. Hủy món ghi `order_items.cancel_reason` (bắt buộc khi `kitchen_status = 'CANCELLED'`) và
    `cancel_approved_by`. Chỉ ghi hai cột này trong lệnh đổi sang `CANCELLED`, nếu không thì `ITEM_LOCKED`.
    Món đã trừ kho (`deducted_at`) cần `cancel_approved_by` có quyền `ORDER_CANCEL`. `order_items` có trigger
    `t_audit`, nên hủy món lưu người làm, người duyệt, giá trị trước và sau.
14. `approval_tokens`: mã duyệt dùng một lần (`used_at`), có hạn (`expires_at`), gắn `approver_id`,
    `requester_id`, `permission_code` và `target`. Backend kiểm PIN rồi cấp mã; dùng mã phải đánh dấu `used_at`
    trong cùng transaction với thao tác.
15. `request_keys` lưu `Idempotency-Key` theo `(key, actor, endpoint)` kèm `body_hash`, `status`, `response`.
    Cùng khóa khác nội dung bị từ chối; backend phát lại `status` và `response` đã lưu.
16. `orders_after` đổi trạng thái món theo trạng thái đơn: `PREPARING` và `READY` kéo theo món, `COMPLETED` đánh
    dấu `SERVED` và bàn chờ dọn (`is_dirty`) nếu hết đơn mở, `CANCELLED` hoàn lại `used_count` ưu đãi, phiếu đổi
    điểm và điểm đã dùng. Trừ kho xảy ra khi món rời `QUEUED` lần đầu và chỉ một lần.
17. Cài đặt mới trong `settings`: `order.takeaway_prepaid` (mặc định `true`), `order.web_expire_minutes` (`30`),
    `payment.vnpay_expire_minutes` (`15`).
18. `cafe_app` được `SELECT, INSERT, UPDATE` trên `approval_tokens`, `request_keys` và thêm `DELETE` trên
    `unknown_login_attempts`.

## V12: nhân sự, xếp ca và chấm công

19. `employees.must_change_password` đánh dấu mật khẩu tạm phải đổi khi đăng nhập; trong lúc bật chỉ cho đổi mật
    khẩu (`403 PASSWORD_CHANGE_REQUIRED` cho các thao tác khác).
20. `attendances` thêm `missing_minutes` (tổng phút trễ vượt `attendance.grace_minutes` và về sớm, không bù bằng làm
    sau ca), `outside_shift` (chấm công không gắn ca) và `ip` (`inet`).
21. Trigger `shift_assignment_guard` trên `shift_assignments` chặn xếp hoặc chuyển ca cho người có đơn nghỉ phép
    `APPROVED` phủ `work_date` (`ON_LEAVE`), và chặn đổi nhân viên, giờ ca hoặc hủy ca đã có bản ghi chấm công
    (`SHIFT_ATTENDED`).
22. Cài đặt mới trong `settings`: `attendance.allowed_ips` (`[]`) và `attendance.early_minutes` (`60`).

## V13: xác thực khách hàng và OTP

23. `otp_codes.request_ip` (`inet`) lưu IP khi yêu cầu mã OTP; kiểm soát giới hạn tối đa 3 mã trong 10 phút,
    hạn 5 phút và tối đa 5 lần nhập sai ở backend (tăng `attempts` trong giao dịch riêng).
24. `customers` thêm `failed_logins`, `login_locked_until`, `last_failed_login_at` dùng chung quy tắc khóa 5
    lần sai của `next_login_attempt(...)`.

## V14: xác nhận phiếu lương

25. `confirm_payslip(p_id bigint)` (`SECURITY DEFINER`) đặt `payslips.confirmed_at = now()` cho phiếu thuộc
    `current_employee_id()` khi `payroll_periods.status IN ('FINALIZED', 'PAID')`, mở đúng một ngoại lệ qua
    `app.confirming_payslip` trong `payroll_guard()` và vẫn chặn mọi sửa đổi trực tiếp khác trên phiếu đã chốt.

## V15: tổng hợp số dư quỹ

26. `fund_balances()` (`SECURITY DEFINER`) trả `fund`, `sales_in`, `sales_refund`, `cash_in`, `cash_out`, `balance`
    cho hai quỹ `CASH` và `BANK`, kiểm tra `has_permission(current_employee_id(), 'REPORT_VIEW')` và gộp cả các dòng
    `cash_transactions` có `employee_id` mà không làm lộ chi tiết lương qua RLS.



