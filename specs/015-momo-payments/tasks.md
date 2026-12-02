# Tasks: Thanh toán MoMo song song VNPAY (015-momo-payments)

- [X] T001 Migration `database/migrations/V16__momo_payments.sql` và kiểm thử SQL `database/tests/13_momo_payments.sql`
- [X] T002 Enum `PaymentProvider` (`MOMO`), `ErrorCode`, cấu hình `AppProperties.Momo`, `application.yaml`, `.env`, `.env.example`, DTOs
- [X] T003 `MomoSigner`, `MomoClient`, `MomoGateway`, mở rộng `PaymentGateway`, và `PaymentGatewayRegistry`
- [X] T004 Định tuyến đa cổng trong `PaymentServiceImpl`, `GatewayResultServiceImpl`, `ExpirePaymentsJob`, `RefundServiceImpl`, `PaymentRepository`
- [X] T005 `MomoController`, cập nhật `VnpayController`, `SecurityConfig`, và `OpenApiTests`
- [X] T006 Cập nhật Frontend customer (`PayPage`, `PayReturnPage`) và POS (`PosPayPage`) hỗ trợ chọn VNPAY / MoMo
- [X] T007 Kiểm thử BE (`MomoSignerTests`, `MomoPaymentsTests`, toàn bộ bộ kiểm thử `004` + `cafe-be`: 206/206 đạt)
- [X] T008 Kiểm thử SQL `01`–`13` + `concurrency.sh`, FE `lint`/`build`/`vitest` (28/28 file, 117/117 test đạt), và kiểm tra tuân thủ hiến pháp
- [ ] T009 Kiểm tra tay với MoMo sandbox khi có khóa `MOMO_PARTNER_CODE`, `MOMO_ACCESS_KEY`, `MOMO_SECRET_KEY` trong `.env` (SC-003)
