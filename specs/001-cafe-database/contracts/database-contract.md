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
