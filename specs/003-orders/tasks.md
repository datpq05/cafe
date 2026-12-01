# Tasks: Đơn hàng, bàn và pha chế

**Input**: `specs/003-orders/`. **Tests**: bắt buộc theo nguyên tắc IV.

## Phase 1: Setup

- [X] T001 Cấu hình hỗ trợ kiểm thử đơn (tạo món, kho, thanh toán) trong `cafe-be/src/test/java/com/artisan/cafe/support/Fixtures.java`

## Phase 2: Foundational

- [X] T002 Sửa bộ lọc file kiểm thử trong `database/run.ps1` (đang chỉ nhận `0[1-9]_`, sẽ bỏ sót `10_` trở đi) rồi viết kiểm thử SQL trong `database/tests/08_orders_foundation.sql`
- [X] T003 Migration `database/migrations/V11__orders_foundation.sql`
- [X] T004 Kiểm thử và thêm claim `typ` trong `configuration/` (G01)
- [X] T005 Khai báo `app.customer_id` trong `configuration/SessionContextTransactionManager.java` (G02)
- [X] T006 Khóa đăng nhập sau 5 lần sai qua interface `service/AuthService.java`, implementation `service/impl/AuthServiceImpl.java` (G05)
- [X] T007 Kiểm thử và viết `configuration/IdempotencyFilter.java`, xử lý idempotency trong `service/impl/`, entity trong `model/`, repository trong `repository/` (G06)
- [X] T008 [P] `service/impl/AfterCommitPublisher.java`
- [X] T009 Kiểm thử và viết interface `service/ApprovalService.java`, implementation `service/impl/ApprovalServiceImpl.java`, `controller/ApprovalController.java` cùng entity, repository, mapper, DTO theo tầng (D12)

## Phase 3: User Story 1 (P1) 🎯 MVP

- [X] T010 [US1] Kiểm thử trong `OrderCreateTests.java`
- [X] T011 [US1] Entity đơn trong `model/`, repository trong `repository/`, mapper trong `mapper/`, DTO trong `dto/request/`, `dto/response/`, enum trong `common/enums/`
- [X] T012 [US1] Interface `service/OrderService.java`, implementation `service/impl/OrderServiceImpl.java` và `controller/OrderController.java`
- [X] T013 [US1] `service/impl/OrderWorkflow.java` xác nhận, hoàn thành (D01, D02)

## Phase 4: User Story 2 (P1)

- [X] T014 [US2] Kiểm thử trong `PublicOrderTests.java`
- [X] T015 [US2] Interface `service/PublicOrderService.java`, implementation `service/impl/PublicOrderServiceImpl.java`, giới hạn IP trong `configuration/`, kiểm tra `v_variant_availability`
- [X] T016 [US2] `service/impl/ExpireOrdersJob.java`

## Phase 5: User Story 3 (P1)

- [X] T017 [US3] Kiểm thử, gồm hai luồng song song, trong `KitchenTests.java`
- [X] T018 [US3] Interface `service/KitchenService.java`, implementation `service/impl/KitchenServiceImpl.java`, `controller/KitchenController.java`, truy vấn trong `repository/`, DTO theo tầng và kênh realtime

## Phase 6: User Story 4 (P2)

- [X] T019 [US4] Kiểm thử trong `TableAndSplitTests.java`
- [X] T020 [US4] Interface `service/TableService.java`, implementation `service/impl/TableServiceImpl.java`, `controller/TableController.java` cùng entity, repository, mapper, DTO theo tầng gồm đặt bàn, dọn bàn
- [X] T021 [US4] Interface `service/OrderSplitService.java`, implementation `service/impl/OrderSplitServiceImpl.java`, chuyển bàn, hủy có duyệt

## Phase 7: Polish

- [X] T022 Chạy toàn bộ kiểm thử, cập nhật `database-contract.md` và Swagger
