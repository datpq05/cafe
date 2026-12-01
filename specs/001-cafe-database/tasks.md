# Tasks: Cơ sở dữ liệu Artisan Cafe

**Input**: Design documents from `/specs/001-cafe-database/`

**Tests**: bắt buộc theo nguyên tắc IV của constitution.

## Phase 1: Setup (Shared Infrastructure)

- [X] T001 Tạo môi trường PostgreSQL trong `database/docker-compose.yml` và `database/.env.example`
- [X] T002 Viết lệnh dựng, nạp mẫu và kiểm thử trong `database/run.ps1`

## Phase 2: Foundational (Blocking Prerequisites)

- [X] T003 Cài đặt, nhân viên, vai trò, quyền trong `database/migrations/V1__foundation.sql`

## Phase 3: User Story 1 - Bán hàng (Priority: P1) 🎯 MVP

- [X] T004 [P] [US1] Kiểm thử bán hàng trong `database/tests/01_sales.sql`
- [X] T005 [US1] Thực đơn trong `database/migrations/V2__menu.sql`
- [X] T006 [US1] Bàn, đơn, thanh toán trong `database/migrations/V4__sales.sql`
- [X] T007 [US1] Quy tắc đơn và thanh toán trong `database/migrations/V7__sales_rules.sql`

## Phase 4: User Story 2 - Kho (Priority: P2)

- [X] T008 [P] [US2] Kiểm thử kho trong `database/tests/02_inventory.sql`
- [X] T009 [US2] Bảng kho và quy tắc trong `database/migrations/V5__inventory.sql`

## Phase 5: User Story 3 - Nhân sự (Priority: P3)

- [X] T010 [P] [US3] Kiểm thử nhân sự trong `database/tests/03_hr.sql`
- [X] T011 [US3] Ca, công, lương trong `database/migrations/V6__hr_finance.sql`

## Phase 6: User Story 4 - Két và báo cáo (Priority: P4)

- [X] T012 [P] [US4] Kiểm thử két và báo cáo trong `database/tests/04_finance.sql`
- [X] T013 [US4] Bảng ca két trong `database/migrations/V4__sales.sql`, thu chi và quy tắc két trong `database/migrations/V6__hr_finance.sql`
- [X] T014 [US4] View báo cáo trong `database/migrations/V8__views.sql`

## Phase 7: User Story 5 - Khách hàng và khuyến mãi (Priority: P5)

- [X] T015 [P] [US5] Kiểm thử điểm, khuyến mãi trong `database/tests/05_loyalty.sql`
- [X] T016 [US5] Bảng khách và khuyến mãi trong `database/migrations/V3__customers_promotions.sql`
- [X] T017 [US5] Quy tắc điểm và mã trong `database/migrations/V7__sales_rules.sql`

## Phase 8: Polish & Cross-Cutting Concerns

- [X] T018 Nhật ký và phân quyền trong `database/migrations/V9__audit_security.sql`
- [X] T019 Kiểm thử nhật ký, quyền trong `database/tests/06_security.sql`
- [X] T020 Dữ liệu mẫu trong `database/seed/seed.sql`
- [X] T021 Kiểm thử đồng thời lượt mã và số gọi trong `database/tests/concurrency.sh`
- [X] T022 Viết `specs/001-cafe-database/data-model.md`, `quickstart.md` và `contracts/database-contract.md`

## Dependencies & Execution Order

Setup → Foundational → US1 → US2 → US3 → US4 → US5 → Polish. Migration chạy theo số phiên bản.
