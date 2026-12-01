# Tasks: Khách hàng, điểm và áp dụng ưu đãi

**Input**: `specs/005-customers-loyalty/`. **Tests**: bắt buộc.

## Phase 1: Setup

- [X] T001 `database/migrations/V13__customer_auth.sql` và `database/tests/10_customer_auth.sql`

## Phase 2: Foundational

- [X] T002 `configuration/CustomerAuthentication.java`, chuyển đổi token `CUSTOMER`, mở `/api/customer/**` trong `configuration/SecurityConfig.java`
- [X] T003 Kênh realtime riêng của khách trong `configuration/WebSocketConfig.java`

## Phase 3: User Story 1 (P1) 🎯 MVP

- [X] T004 [US1] Kiểm thử `CustomerAuthTests.java`
- [X] T005 [US1] Khách hàng trong `model/`, `repository/`, `mapper/`, `dto/request/`, `dto/response/`, `controller/`, interface `service/` và implementation `service/impl/`: OTP, đăng nhập, hồ sơ, đơn của tôi, nhận đơn

## Phase 4: User Story 3 (P1)

- [X] T006 [P] [US3] Kiểm thử bảng dữ liệu `DiscountCalculatorTests.java`
- [X] T007 [US3] `utils/DiscountCalculator.java`
- [X] T008 [US3] Kiểm thử tích hợp và đồng thời `PromotionTests.java`
- [X] T009 [US3] Interface `service/OrderDiscountService.java`, implementation `service/impl/OrderDiscountServiceImpl.java` (D06, D07) và API POS, web trong `controller/`

## Phase 5: User Story 2 (P1)

- [X] T010 [US2] Kiểm thử `LoyaltyTests.java`
- [X] T011 [US2] Điểm, hạng, quà, phiếu, điều chỉnh trong `model/`, `repository/`, `mapper/`, `dto/request/`, `dto/response/`, `controller/`, interface `service/` và implementation `service/impl/`

## Phase 6: User Story 4 (P3)

- [X] T012 [P] [US4] Kiểm thử và yêu thích, đánh giá
- [X] T013 [P] [US4] Kiểm thử và thông báo, nghe sự kiện đơn sau commit

## Phase 7: Polish

- [X] T014 Quản trị khách, chạy toàn bộ kiểm thử
