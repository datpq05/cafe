# Tasks: Thanh toán MoMo song song VNPAY (015-momo-payments)

- [X] T001 Migration `database/migrations/V16__momo_payments.sql` và kiểm thử SQL `database/tests/13_momo_payments.sql`
- [X] T002 Enum `PaymentProvider` (`MOMO`), `ErrorCode`, cấu hình `AppProperties.Momo`, `application.yaml`, `.env`, `.env.example`, DTOs
- [X] T003 `MomoSigner`, `MomoClient`, `MomoGateway`, mở rộng `PaymentGateway`, và `PaymentGatewayRegistry`
- [X] T004 Định tuyến đa cổng trong `PaymentServiceImpl`, `GatewayResultServiceImpl`, `ExpirePaymentsJob`, `RefundServiceImpl`, `PaymentRepository`
- [X] T005 `MomoController`, cập nhật `VnpayController`, `SecurityConfig`, và `OpenApiTests`
- [X] T006 Cập nhật Frontend customer (`PayPage`, `PayReturnPage`) và POS (`PosPayPage`) hỗ trợ chọn VNPAY / MoMo
- [X] T007 Kiểm thử BE (`MomoSignerTests`, `MomoPaymentsTests`, toàn bộ bộ kiểm thử `004` + `cafe-be`: 206/206 đạt)
- [X] T008 Kiểm thử SQL `01`–`13` + `concurrency.sh`, FE `lint`/`build`/`vitest` (28/28 file, 117/117 test đạt), và kiểm tra tuân thủ hiến pháp
- [X] T009 Kiểm tra tay với MoMo sandbox khi có khóa `MOMO_PARTNER_CODE`, `MOMO_ACCESS_KEY`, `MOMO_SECRET_KEY` trong `.env` (SC-003)

## Sửa lỗi sau kiểm tra tay (03/12/2026)

- [X] T010 Giao dịch cổng bị khách hủy làm kẹt đơn ("Đơn không còn số tiền cần thu") khi API tra cứu VNPAY sandbox trả `99`: ghi nhận thất bại có chữ ký từ trang trả về/IPN theo danh sách mã thất bại chắc chắn; IPN không đánh `FAILED` với mã mơ hồ (VNPAY `07`, `99`); trang trả về không trả JSON lỗi khi tra cứu lỗi; chọn lại cổng báo lỗi rõ khi chưa xác định được giao dịch cũ. Quyết định chủ dự án: chỉ tin kết quả **thất bại** có chữ ký, thành công vẫn qua tra cứu hoặc IPN (FR-008 giữ nguyên).
- [X] T011 Cờ dev `VNPAY_TRUST_SIGNED_RETURN` (mặc định `false`): khi bật và tra cứu VNPAY ném lỗi hoặc phản hồi tra cứu không có chữ ký hợp lệ (ví dụ `99` không ký), trang trả về ghi nhận `PAID` từ tham số có chữ ký hợp lệ, đúng số tiền, `vnp_ResponseCode=00` và `vnp_TransactionStatus=00` (dùng chung luồng ghi nhận như IPN, kể cả thành công đến muộn và `NEEDS_REVIEW`). Quyết định chủ dự án 03/12/2026: dự án chỉ chạy local, nhiều máy dùng chung một mã TMN nên chỉ một máy nhận được IPN, và API tra cứu VNPAY sandbox đang trả `99`. **Lệch FR-008 / 004 US2.7 khi bật cờ**, ghi vào Complexity Tracking; không bật ở môi trường thật; log cảnh báo khi khởi động nếu cờ bật.

## Complexity Tracking

| Lệch | Vì sao cần | Phương án đơn giản hơn đã loại |
|---|---|---|
| T011: khi bật `VNPAY_TRUST_SIGNED_RETURN`, trang trả về VNPAY ghi nhận `PAID` từ tham số có chữ ký mà không cần tra cứu thành công (lệch 015 FR-008, 004 US2.7). Chỉ áp dụng khi tra cứu ném lỗi hoặc phản hồi tra cứu không có chữ ký hợp lệ; phản hồi tra cứu hợp lệ (kể cả `04`, `07`) luôn được tôn trọng; mã khác `00/00` không bao giờ được ghi nhận. | Dự án chỉ chạy local trên nhiều máy dùng chung một mã TMN; IPN chỉ tới một máy, và API tra cứu VNPAY sandbox trả `99` cho mọi request (03/12/2026). | Mỗi máy một tài khoản sandbox và ngrok riêng (đúng spec, nhưng chủ dự án chọn không làm); chờ VNPAY sửa API tra cứu (không biết khi nào). Rủi ro chấp nhận: chữ ký HMAC-SHA512 chỉ tạo được khi có secret; cờ mặc định tắt và log cảnh báo khi bật. |
