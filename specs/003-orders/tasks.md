# Tasks: Đơn hàng, bàn và pha chế

**Input**: `specs/003-orders/`. **Tests**: bắt buộc theo nguyên tắc IV.

## Phase 1: Setup

- [X] T001 Cấu hình hỗ trợ kiểm thử đơn (tạo món, kho, thanh toán) trong `cafe-be/src/test/java/com/artisan/cafe/support/Fixtures.java`

## Phase 2: Foundational

- [X] T002 Sửa bộ lọc file kiểm thử trong `database/run.ps1` (đang chỉ nhận `0[1-9]_`, sẽ bỏ sót `10_` trở đi) rồi viết kiểm thử SQL trong `database/tests/08_orders_foundation.sql`
- [X] T003 Migration `database/migrations/V11__orders_foundation.sql`
- [ ] T004 Kiểm thử và thêm claim `typ` trong `common/security/` (G01)
- [ ] T005 Khai báo `app.customer_id` trong `common/db/SessionContextTransactionManager.java` (G02)
- [ ] T006 Khóa đăng nhập sau 5 lần sai trong `auth/AuthService.java` (G05)
- [ ] T007 Kiểm thử và viết `common/idempotency/` (G06)
- [ ] T008 [P] `common/realtime/AfterCommitPublisher.java`
- [ ] T009 Kiểm thử và viết `approval/` (D12)

## Phase 3: User Story 1 (P1) 🎯 MVP

- [ ] T010 [US1] Kiểm thử trong `OrderCreateTests.java`
- [ ] T011 [US1] Entity, repository, mapper, DTO trong `order/`
- [ ] T012 [US1] `OrderService` và `OrderController`
- [ ] T013 [US1] `OrderWorkflow` xác nhận, hoàn thành (D01, D02)

## Phase 4: User Story 2 (P1)

- [ ] T014 [US2] Kiểm thử trong `PublicOrderTests.java`
- [ ] T015 [US2] `PublicOrderService`, giới hạn IP, kiểm tra `v_variant_availability`
- [ ] T016 [US2] `ExpireOrdersJob`

## Phase 5: User Story 3 (P1)

- [ ] T017 [US3] Kiểm thử, gồm hai luồng song song, trong `KitchenTests.java`
- [ ] T018 [US3] `kitchen/` và kênh realtime

## Phase 6: User Story 4 (P2)

- [ ] T019 [US4] Kiểm thử trong `TableAndSplitTests.java`
- [ ] T020 [US4] `table/` gồm đặt bàn, dọn bàn
- [ ] T021 [US4] `OrderSplitService`, chuyển bàn, hủy có duyệt

## Phase 7: Polish

- [ ] T022 Chạy toàn bộ kiểm thử, cập nhật `database-contract.md` và Swagger
