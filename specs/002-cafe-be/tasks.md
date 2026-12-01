# Tasks: Nền tảng backend cafe-be

**Input**: Design documents from `/specs/002-cafe-be/`

## Phase 1: Setup (Shared Infrastructure)

- [X] T001 Tạo khung Maven trong `cafe-be/pom.xml`
- [X] T002 Cấu hình trong `cafe-be/src/main/resources/application.yaml`

## Phase 2: Foundational (Blocking Prerequisites)

- [X] T003 Khai báo người thao tác trong `cafe-be/src/main/java/com/artisan/cafe/common/db/`
- [X] T004 Xử lý lỗi trong `cafe-be/src/main/java/com/artisan/cafe/common/error/`
- [X] T005 Migration `database/migrations/V10__vnpay.sql` và kiểm thử `database/tests/07_vnpay.sql`

## Phase 3: User Story 1 - Đăng nhập và quyền (Priority: P1) 🎯 MVP

- [X] T006 [US1] Kiểm thử trong `cafe-be/src/test/java/com/artisan/cafe/AuthAndPermissionTests.java`
- [X] T007 [US1] Bảo mật trong `cafe-be/src/main/java/com/artisan/cafe/common/security/`
- [X] T008 [US1] Đăng nhập trong `cafe-be/src/main/java/com/artisan/cafe/auth/`

## Phase 4: User Story 2 - Thực đơn (Priority: P2)

- [X] T009 [US2] Kiểm thử trong `cafe-be/src/test/java/com/artisan/cafe/MenuTests.java`
- [X] T010 [US2] API trong `cafe-be/src/main/java/com/artisan/cafe/menu/`

## Phase 5: User Story 3 - Docker (Priority: P3)

- [X] T011 [US3] `cafe-be/Dockerfile`, `docker-compose.yml`, `cafe-be/README.md`

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T012 Kênh realtime trong `cafe-be/src/main/java/com/artisan/cafe/common/config/WebSocketConfig.java`
- [X] T013 Chạy toàn bộ kiểm thử và chạy thật bằng Docker
