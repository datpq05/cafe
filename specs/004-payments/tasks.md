# Tasks: Thanh toán, VNPAY, hoàn tiền và ca két

**Input**: `specs/004-payments/`. **Tests**: bắt buộc.

## Phase 1: Setup

- [ ] T001 Cấu hình `app.vnpay` trong `application.yaml`, `configuration/AppProperties.java`, `docker-compose.yml`, `database/.env.example`

## Phase 2: Foundational

- [ ] T002 Giao diện `service/PaymentGateway.java`, entity `model/Payment.java`, `model/PaymentRefund.java`, `model/PaymentGatewayEvent.java`

## Phase 3: User Story 1 (P1) 🎯 MVP

- [ ] T003 [US1] Kiểm thử `CashShiftTests.java` gồm số trên canvas
- [ ] T004 [US1] Interface `service/CashShiftService.java`, implementation `service/impl/CashShiftServiceImpl.java`, `controller/CashShiftController.java` cùng entity, repository, mapper, DTO theo tầng
- [ ] T005 [US1] Thu CASH, CARD, EWALLET qua interface `service/PaymentService.java`, implementation `service/impl/PaymentServiceImpl.java`

## Phase 4: User Story 2 (P1)

- [ ] T006 [P] [US2] Kiểm thử chữ ký với vector tự tính và ký tự tiếng Việt, `VnpaySignerTests.java`
- [ ] T007 [US2] `utils/VnpaySigner.java`, `service/impl/VnpayClient.java`, `service/impl/VnpayGateway.java`
- [ ] T008 [US2] Kiểm thử IPN `VnpayIpnTests.java`, gồm 10 lần song song và đến muộn
- [ ] T009 [US2] Interface `service/GatewayResultService.java`, implementation `service/impl/GatewayResultServiceImpl.java` và `controller/VnpayController.java`
- [ ] T010 [US2] `service/impl/ExpirePaymentsJob.java`

## Phase 5: User Story 3 (P2)

- [ ] T011 [US3] Kiểm thử và chia đều, nhiều hình thức, hủy giao dịch chờ
- [ ] T012 [US3] Kiểm thử và giảm giá tay

## Phase 6: User Story 4 (P2)

- [ ] T013 [US4] Kiểm thử hoàn tiền song song và hoàn VNPAY với máy chủ giả
- [ ] T014 [US4] Interface `service/RefundService.java`, implementation `service/impl/RefundServiceImpl.java`
- [ ] T015 [US4] Interface `service/InvoiceService.java`, implementation `service/impl/InvoiceServiceImpl.java`, `controller/InvoiceController.java`, truy vấn trong `repository/`, mapper và DTO theo tầng

## Phase 7: Polish

- [ ] T016 Danh sách cần xử lý, chạy toàn bộ kiểm thử
- [ ] T017 Kiểm tra tay với VNPAY sandbox khi nhóm có khóa, ghi kết quả vào `specs/004-payments/quickstart.md`
