# Tasks: Khách hàng, điểm và áp dụng ưu đãi

**Input**: `specs/005-customers-loyalty/`. **Tests**: bắt buộc.

## Phase 1: Setup

- [ ] T001 `database/migrations/V13__customer_auth.sql` và `database/tests/10_customer_auth.sql`

## Phase 2: Foundational

- [ ] T002 `CustomerAuthentication`, chuyển đổi token `CUSTOMER`, mở `/api/customer/**` trong `SecurityConfig`
- [ ] T003 Kênh realtime riêng của khách trong `WebSocketConfig`

## Phase 3: User Story 1 (P1) 🎯 MVP

- [ ] T004 [US1] Kiểm thử `CustomerAuthTests.java`
- [ ] T005 [US1] `customer/` OTP, đăng nhập, hồ sơ, đơn của tôi, nhận đơn

## Phase 4: User Story 3 (P1)

- [ ] T006 [P] [US3] Kiểm thử bảng dữ liệu `DiscountCalculatorTests.java`
- [ ] T007 [US3] `discount/DiscountCalculator.java`
- [ ] T008 [US3] Kiểm thử tích hợp và đồng thời `PromotionTests.java`
- [ ] T009 [US3] `discount/OrderDiscountService.java` (D06, D07) và API POS, web

## Phase 5: User Story 2 (P1)

- [ ] T010 [US2] Kiểm thử `LoyaltyTests.java`
- [ ] T011 [US2] `loyalty/` điểm, hạng, quà, phiếu, điều chỉnh

## Phase 6: User Story 4 (P3)

- [ ] T012 [P] [US4] Kiểm thử và yêu thích, đánh giá
- [ ] T013 [P] [US4] Kiểm thử và thông báo, nghe sự kiện đơn sau commit

## Phase 7: Polish

- [ ] T014 Quản trị khách, chạy toàn bộ kiểm thử
