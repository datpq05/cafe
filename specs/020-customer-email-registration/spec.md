# Spec 020 — Đăng ký khách hàng: tự đăng ký (mã qua email) và nhân viên đăng ký thay

Ngày 02/12/2026 · Chủ dự án chọn 2 luồng: (1) khách tự đăng ký bằng số điện thoại, nhận mã xác thực qua **email**;
(2) **nhân viên** đăng ký thay khách tại quầy.

## Bối cảnh

- OTP hiện chỉ được ghi log ở profile dev, **không gửi tới khách** → chưa dùng được khi vận hành.
- `customers` đã có `phone` (unique), `email` (unique), `password_hash`. Bảng `otp_codes` lưu mã theo số điện thoại.
- Số điện thoại là định danh chính: tích điểm, tìm khách ở POS đều theo số điện thoại.
- Đăng nhập bằng số điện thoại + mật khẩu (`POST /api/customer/auth/login`) đã có.

## Quyết định

1. Mã xác thực 6 số gửi qua **email** (không SMS). Hết hạn 10 phút, tối đa 5 lần nhập sai, tối đa 5 mã/10 phút/email
   và/hoặc số điện thoại (giữ cơ chế giới hạn hiện có). Lưu băm (như hiện tại), không log mã ngoài profile dev.
2. Gửi email qua SMTP (`spring-boot-starter-mail`). Cấu hình `.env`: `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`,
   `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_STARTTLS`. Dev: dịch vụ **Mailpit** trong `docker-compose.yml`
   (SMTP `localhost:1025`, giao diện `http://localhost:8025`) — mặc định khi không cấu hình gì.
   Gửi mail **sau khi commit** giao dịch; lỗi gửi không làm hỏng dữ liệu, trả lỗi rõ ràng `EMAIL_SEND_FAILED` để khách gửi lại.
3. Email mẫu tiếng Việt, có tên quán, mã, thời hạn; không chứa mật khẩu.
4. Trạng thái tài khoản khách: thêm `email_verified_at`, `registered_by` (nhân viên tạo, null nếu khách tự tạo),
   `activated_at` (khi khách đặt mật khẩu lần đầu). Migration V24.
5. Không xóa vật lý; mọi tạo/kích hoạt/đổi email ghi `audit_log`.

## Luồng 1 — Khách tự đăng ký

1. `POST /api/customer/auth/register` `{ phone, fullName, email, password }` → kiểm tra hợp lệ, gửi mã tới email,
   trả `{ sent: true, expiresInSeconds, maskedEmail }` (vd `th***@gmail.com`). Chưa tạo tài khoản hoạt động.
2. `POST /api/customer/auth/register/verify` `{ phone, email, code }` → đúng mã: tạo (hoặc kích hoạt) khách, đặt
   mật khẩu, `email_verified_at = now`, trả token đăng nhập như `/otp/verify` hiện tại.
3. Quy tắc chống chiếm tài khoản:
   - Số điện thoại đã có tài khoản **đã kích hoạt** (có mật khẩu hoặc email đã xác thực) → từ chối
     `CUSTOMER_ALREADY_REGISTERED` ("Số điện thoại đã có tài khoản, hãy đăng nhập hoặc dùng Quên mật khẩu").
   - Số do nhân viên tạo, **chưa kích hoạt**, đã có email → chỉ cho đăng ký nếu email khách nhập **trùng** email đó
     (không phân biệt hoa thường); khác → `CUSTOMER_EMAIL_MISMATCH` ("Vui lòng dùng email đã đăng ký tại quầy hoặc nhờ quầy cập nhật").
   - Số do nhân viên tạo, chưa kích hoạt, **chưa có email** → từ chối `CUSTOMER_NEEDS_COUNTER` ("Nhờ quầy thêm email
     cho số điện thoại này để kích hoạt") — tránh người lạ chiếm điểm.
   - Email đã thuộc khách khác → `EMAIL_IN_USE`.
   - Thành công: giữ nguyên điểm, lịch sử đơn của khách do nhân viên tạo.

## Luồng 2 — Nhân viên đăng ký thay (POS)

1. `POST /api/pos/customers` (đã có, quyền như hiện tại) nhận thêm `email` tùy chọn; ghi `registered_by`.
   Trùng số điện thoại → trả khách hiện có (như hiện tại), không ghi đè tên/email.
2. Nếu có email: gửi mã 6 số để khách xác minh tại quầy. Sau khi xác minh thành công, gửi email thứ hai chứa liên kết đặt mật khẩu một lần, hết hạn sau 10 phút. Mã tại quầy không được đưa vào URL; token liên kết ngẫu nhiên được đặt trong fragment của URL.
3. `PUT /api/pos/customers/{id}/email` — nhân viên thêm/sửa email cho khách **chưa kích hoạt** (khách đã kích hoạt
   tự đổi trong tài khoản); gửi lại email kích hoạt. Ghi audit.
4. `POST /api/pos/customers/{id}/activation/resend` — gửi lại email kích hoạt (giới hạn như mã).
5. Khách kích hoạt qua liên kết: `POST /api/customer/auth/activate-link` `{ phone, token, password }` → đặt mật khẩu,
   `activated_at`, `email_verified_at`, trả token.

## Quên mật khẩu

`POST /api/customer/auth/otp` với `purpose = RESET_PASSWORD` gửi mã tới **email đã xác thực** của số điện thoại
(không tiết lộ việc số có tồn tại hay không: luôn trả thành công giả khi không có email). `POST /password/reset` giữ nguyên.

## Giao diện

- Trang đăng nhập khách: tab "Đăng nhập" (số điện thoại + mật khẩu) / "Đăng ký" (số điện thoại, tên, email,
  mật khẩu + nhập lại → bước nhập mã 6 số, đếm ngược gửi lại 60 giây, hiện email đã che) / "Quên mật khẩu" (mã qua email).
- Trang `/activate`: mở từ liên kết trong email và đặt mật khẩu, không nhập mã xác nhận.
- POS (thanh toán, chọn khách): form tạo khách thêm ô email tùy chọn + ghi chú "Khách sẽ nhận email kích hoạt";
  chi tiết khách chưa kích hoạt có nút "Thêm/sửa email" và "Gửi lại email kích hoạt"; nhãn "Chưa kích hoạt".
- Thông báo lỗi tiếng Việt theo mã lỗi ở trên.

## Tình huống chấp nhận

1. Khách mới đăng ký → nhận mã ở email (Mailpit) → nhập đúng → đăng nhập được bằng số điện thoại + mật khẩu.
2. Nhập sai mã 5 lần → mã bị khóa, phải gửi mã mới. Mã quá 10 phút → hết hạn.
3. Số đã có tài khoản kích hoạt → không đăng ký lại được.
4. Nhân viên tạo khách có email → khách nhận email kích hoạt → đặt mật khẩu → thấy điểm đã tích trước đó.
5. Nhân viên tạo khách không email → khách tự đăng ký bị yêu cầu nhờ quầy thêm email; quầy thêm email → khách kích hoạt được.
6. Người lạ đăng ký bằng số của khách do quầy tạo nhưng email khác → bị từ chối.
7. Quên mật khẩu → mã tới email đã xác thực → đặt mật khẩu mới.
8. SMTP lỗi → báo "Chưa gửi được email, thử lại sau", không tạo/khóa dữ liệu sai.

## Bổ sung hợp đồng (02/12/2026)

- `PUT /api/pos/customers/{id}/email` body `{ "email": "khach@example.com" }` → `200` trả khách (cùng shape với
  `GET /api/pos/customers`), gửi lại email kích hoạt. Khách đã kích hoạt → `409 CUSTOMER_ALREADY_REGISTERED`.
- `POST /api/pos/customers/{id}/activation/resend` không có body → `202 { "sent": true, "expiresInSeconds": 600, "maskedEmail": "..." }`.
- Khách trả về ở POS/admin có thêm: `email`, `activated` (boolean), `registeredByStaff` (boolean).

## Quyết định sau review bảo mật (02/12/2026)

- **Mục 4 (đăng ký tiết lộ trạng thái số/email) — chấp nhận rủi ro, giữ thông báo cụ thể.** Thông tin lộ ra chỉ là
  "số/email này có phải khách của quán", không lộ điểm, tên hay đơn. Thông báo cụ thể giúp khách do quầy tạo biết cần
  dùng email đã đăng ký hoặc nhờ quầy, tránh dồn việc cho nhân viên. Giảm thiểu: giới hạn gửi mã theo IP (mục 2),
  theo số điện thoại và email; luồng Quên mật khẩu trả phản hồi giống nhau cho mọi trường hợp (mục 3).
  Xem lại nếu phát hiện dò hàng loạt trong nhật ký.
