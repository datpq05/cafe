# Implementation Plan: Thanh toán, VNPAY, hoàn tiền và ca két

**Branch**: `004-payments` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

Thanh toán, VNPAY, ca két và hóa đơn dùng package theo tầng (ROADMAP §4, D19):
entity trong `model/`, repository trong `repository/`, mapper trong `mapper/`, DTO trong `dto/request/`, `dto/response/`,
controller trong `controller/`; interface service trong `service/`, implementation trong `service/impl/`.
`service/PaymentGateway` là interface; `VnpayClient`, `VnpayGateway`, `ExpirePaymentsJob` trong `service/impl/`;
`VnpaySigner` thuần trong `utils/`, cấu hình trong `configuration/`, enum trong `common/enums/`.
Dùng `RestClient` đã duyệt. Không cần migration.

## Constitution Check

Đạt cả sáu nguyên tắc: tiền số nguyên, bút toán hoàn chỉ thêm, duyệt bằng mã một lần, kiểm thử lặp và song song,
bí mật chỉ trong biến môi trường, không có giao diện.

## VNPAY

Cấu hình: `app.vnpay.tmn-code`, `hash-secret`, `pay-url`, `api-url`, `return-url`; lấy từ `VNPAY_*` trong `.env`, thêm
vào `docker-compose.yml`.

- **URL thanh toán**: GET `https://sandbox.vnpayment.vn/paymentv2/vpcpay.html`. Tham số `vnp_Version=2.1.0`,
  `vnp_Command=pay`, `vnp_TmnCode`, `vnp_Amount` (VND x 100), `vnp_CurrCode=VND`, `vnp_TxnRef`, `vnp_OrderInfo` (không dấu),
  `vnp_OrderType=other`, `vnp_Locale=vn`, `vnp_ReturnUrl`, `vnp_IpAddr`, `vnp_CreateDate`, `vnp_ExpireDate`
  (`yyyyMMddHHmmss`, GMT+7). Bỏ tham số rỗng, xếp tên tăng dần, mã hóa URL tên và giá trị, nối bằng `&`, ký HMAC-SHA512,
  gắn `vnp_SecureHash`.
- `vnp_TxnRef` = `payments.provider_txn_ref`, tạo mới mỗi lần, duy nhất. `vnp_CreateDate` lấy từ `payments.created_at`
  để tra cứu và hoàn dùng lại đúng giá trị.
- **IPN**: GET `/api/public/vnpay/ipn`. Bỏ `vnp_SecureHash`, `vnp_SecureHashType` rồi ký lại. Thành công khi
  `vnp_ResponseCode = 00` và `vnp_TransactionStatus = 00`. Trả JSON `RspCode`: `00`, `01`, `02`, `04`, `97`, `99`.
- **Tra cứu**: POST JSON `https://sandbox.vnpayment.vn/merchant_webapi/api/transaction`, `vnp_Command=querydr`. Chuỗi ký:
  `RequestId|Version|Command|TmnCode|TxnRef|TransactionDate|CreateDate|IpAddr|OrderInfo`. Phải kiểm tra chữ ký trả về:
  `ResponseId|Command|ResponseCode|Message|TmnCode|TxnRef|Amount|BankCode|PayDate|TransactionNo|TransactionType|TransactionStatus|OrderInfo|PromotionCode|PromotionAmount`.
- **Hoàn**: cùng URL, `vnp_Command=refund`, loại `02` toàn phần, `03` một phần. Chuỗi ký theo tài liệu hoàn tiền của VNPAY;
  người code phải mở https://sandbox.vnpayment.vn/apis/docs/truy-van-hoan-tien/querydr%26refund.html để đối chiếu trước khi viết.
- Thẻ thử công khai ở https://sandbox.vnpayment.vn/apis/vnpay-demo/.

## API

Trước khi có 005, thanh toán không tự áp ưu đãi; 005 nối vào bước mở màn thanh toán (D07).

| Method, path | Quyền | Ghi chú |
|---|---|---|
| GET `/api/pos/cash-shifts/current` | `CASH_SHIFT` | kèm số phải có tạm tính |
| POST `/api/pos/cash-shifts` | `CASH_SHIFT` | `{register, openingCash, clockIn}`; `clockIn` gọi chấm công khi có 008 |
| POST `/api/pos/cash-shifts/{id}/close` | `CASH_SHIFT` | `{countedCash, reason?, leftForNext, handedTo}` |
| POST `/api/pos/cash-shifts/{id}/approve` | `CASH_APPROVE` | |
| POST `/api/pos/orders/{id}/payments` | `ORDER_PAYMENT` | `{method, amount, tendered?}` cho CASH, CARD, EWALLET |
| POST `/api/pos/orders/{id}/vnpay` | `ORDER_PAYMENT` | `{amount?}` → `{paymentUrl, paymentId}`; FE vẽ QR từ URL |
| POST `/api/public/orders/{guestToken}/vnpay` | không | toàn bộ số còn thiếu |
| POST `/api/pos/payments/{id}/cancel` | `ORDER_PAYMENT` | tra cứu trước |
| GET `/api/public/vnpay/ipn`, `/api/public/vnpay/return` | không | return chuyển hướng về FE |
| POST `/api/pos/payments/{id}/refunds` | `ORDER_PAYMENT` | `{amount, orderItemId?, reason, method, approvalToken}` |
| POST, DELETE `/api/pos/orders/{id}/discounts/manual` | `ORDER_PAYMENT` | `{amount, reason, approvalToken}` |
| GET `/api/pos/orders/{id}/invoice` | `ORDER_PAYMENT` | dữ liệu in |
| GET `/api/pos/invoices?q&date&page` | `ORDER_PAYMENT` | |
| GET `/api/admin/payments/review` | `REPORT_VIEW` | thông báo `NEEDS_REVIEW` |

## Luồng ghi nhận cổng (dùng chung cho IPN, trả về, tra cứu)

1. Kiểm tra chữ ký; sai thì ghi `REJECTED`, dừng.
2. Transaction: `SELECT payment FOR UPDATE` theo `provider_txn_ref`. Không có: `01`.
3. So tiền x 100. Lệch: `04`, ghi `REJECTED`.
4. Đã `PAID` hoặc `REFUNDED`: ghi `DUPLICATE`, `02`.
5. Thành công: đổi `PAID`, `external_ref = vnp_TransactionNo`. Trigger từ chối với `ORDER_CANCELLED` hoặc
   `PAYMENT_EXCEEDS_TOTAL` thì dùng savepoint, ghi `NEEDS_REVIEW`, trả `00` cho cổng.
6. Không thành công: đổi `FAILED` nếu đang `PENDING`, ghi `APPLIED`.

## Chỗ dễ sai

- Đơn đang `PENDING` bị khóa sửa; luôn có đường hủy giao dịch chờ.
- Thứ tự khóa: đơn trước, giao dịch sau, giống trigger; đọc `order_id` trước rồi khóa đơn.
- Hoàn VNPAY: ghi thông báo `REFUND` trạng thái chờ trước khi gọi; có thông báo chờ thì không gọi lại.
- `ExpirePaymentsJob` chạy mỗi phút, mỗi giao dịch một transaction, bỏ qua dòng đang khóa.
- Không tin `vnp_IpAddr`, không ghi toàn bộ tham số chứa chữ ký vào log ứng dụng; `payload` được phép lưu.

## Complexity Tracking

Không có vi phạm.
