# Hợp đồng API — Khách

Các API dưới đây công khai, không cần token. Lỗi có dạng
`{"code":"OTP_INVALID","message":"Mã OTP không hợp lệ","fields":null}`.
Trường không hợp lệ trả 400 `INVALID_INPUT`. Mật khẩu tối thiểu 8 ký tự; mã gồm 6 chữ số.

## POST /api/customer/auth/register

Request:
```json
{"phone":"0901234567","fullName":"Nguyễn An","email":"an@example.com","password":"matkhau123"}
```
Response 202:
```json
{"sent":true,"expiresInSeconds":600,"maskedEmail":"an***@example.com"}
```
Lỗi: 409 `CUSTOMER_ALREADY_REGISTERED`, `CUSTOMER_EMAIL_MISMATCH`,
`CUSTOMER_NEEDS_COUNTER`, `EMAIL_IN_USE`; 429 `OTP_RATE_LIMITED`;
502 `EMAIL_SEND_FAILED`. Email so sánh không phân biệt hoa thường.

## POST /api/customer/auth/register/verify

Request:
```json
{"phone":"0901234567","email":"an@example.com","code":"123456"}
```
Response 200 (cùng cấu trúc `/otp/verify`; giá trị hạng chỉ là ví dụ):
```json
{"accessToken":"eyJ...","expiresAt":"2026-12-02T12:00:00Z","customer":{"id":1,"fullName":"Nguyễn An","phone":"0901234567","email":"an@example.com","avatarUrl":null,"birthday":null,"address":null,"taxCode":null,"companyName":null,"invoiceEmail":null,"unreadNotificationCount":0,"pointsBalance":0,"totalSpent":0,"tierCode":"BRONZE","tierName":"Đồng","tierDiscountPercent":0,"active":true,"hasPassword":true,"activated":true,"registeredByStaff":false}}
```
Lỗi: 400 `OTP_INVALID` (sai, hết hạn hoặc khóa), 409 các mã chống chiếm tài khoản
như API register, 423 khi khách bị khóa.

## POST /api/customer/auth/activate

Request:
```json
{"phone":"0901234567","code":"123456","password":"matkhau123"}
```
Response 200: cùng cấu trúc token và customer như `/register/verify`.
Lỗi: 400 `OTP_INVALID`; 409 `CUSTOMER_ALREADY_REGISTERED`; 423 khi khách bị khóa.
Mã kích hoạt phải gắn với email hiện tại của khách.

## POST /api/customer/auth/otp — quên mật khẩu

Request: `{"phone":"0901234567","purpose":"RESET_PASSWORD"}`.
Response 200: `{"sent":true,"expiresInSeconds":600}` kể cả khi không có khách,
không có email đã xác thực, bị giới hạn hoặc gửi email thất bại. Nếu đủ điều kiện,
gửi mã qua email sau commit; lỗi gửi được ghi nhận nội bộ.
`POST /api/customer/auth/password/reset` nhận
`{"phone":"0901234567","otp":"123456","newPassword":"matkhaumoi123"}`:
200 khi thành công; 400 `OTP_INVALID` khi mã sai, hết hạn, đã dùng, hoặc email đã đổi.
Sau khi đặt lại, kích hoạt, xác minh đăng ký hoặc đổi mật khẩu qua
`PUT /api/customer/me/password`, token khách có `iat` trước giây đổi mật khẩu bị
từ chối 401; token cấp cùng giây vẫn hợp lệ. Token nhân viên không bị ảnh hưởng.

Mã email có hiệu lực 10 phút, tối đa 5 lần nhập sai, tối đa 5 mã trong 10 phút
theo số điện thoại hoặc email, và mặc định tối đa 20 mã mỗi giờ theo IP
(`CAFE_OTP_MAX_PER_IP_HOUR`). Chỉ mã gửi thành công gần nhất của từng mục đích có hiệu lực;
gửi thất bại không vô hiệu mã cũ. Các lần gửi thất bại vẫn tính vào hạn mức.
Không có phép tính tiền hoặc quy tắc làm tròn trong các API này.

## API POS — quyền ORDER_CREATE

`GET /api/pos/customers?q=...` trả danh sách khách (tối đa 30). `POST /api/pos/customers`
nhận `{"fullName":"Nguyễn An","phone":"0901234567","email":"an@example.com"}` (email tùy chọn),
trả 201, ví dụ:
```json
{"id":1,"fullName":"Nguyễn An","phone":"0901234567","email":"an@example.com","pointsBalance":0,"activated":false,"registeredByStaff":true,"activationEmailSent":true}
```
Trùng số điện thoại trả khách hiện có, không thay tên/email và không gửi mã. Với khách mới có email,
`activationEmailSent=false` nghĩa là đã lưu khách nhưng gửi email thất bại; có thể gửi lại.
Lỗi: 400 `INVALID_INPUT`, 409 `EMAIL_IN_USE`, 429 `OTP_RATE_LIMITED`, 403 thiếu quyền.

`PUT /api/pos/customers/{id}/email`, body `{"email":"an@example.com"}` trả 200 cùng shape khách,
ghi audit và gửi mã sau commit. Lỗi: 400 `INVALID_INPUT`, 404 không tìm thấy,
409 `EMAIL_IN_USE` hoặc `CUSTOMER_ALREADY_REGISTERED`, 429 `OTP_RATE_LIMITED`,
502 `EMAIL_SEND_FAILED` (email đã được lưu), 403 thiếu quyền. Khi vượt hạn mức,
giao dịch đổi email và tạo mã cùng rollback; email cũ được giữ nguyên.

`POST /api/pos/customers/{id}/activation/resend` không body, trả 202:
`{"sent":true,"expiresInSeconds":600,"maskedEmail":"an***@example.com"}`.
Lỗi: 400 `EMAIL_REQUIRED`, 404 không tìm thấy, 409 `CUSTOMER_ALREADY_REGISTERED`,
429 `OTP_RATE_LIMITED`, 502 `EMAIL_SEND_FAILED`, 403 thiếu quyền.
Link email có số điện thoại nhưng không có mã; mã chỉ có hiệu lực với email hiện tại.
