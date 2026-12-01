# Tasks: Quản trị thực đơn, công thức và khuyến mãi

**Input**: `specs/006-menu-admin/`. **Tests**: bắt buộc cho giá, công thức, khuyến mãi.

## Phase 1: Setup

- [X] T001 Volume ảnh trong `docker-compose.yml`, `app.media-dir` trong `configuration/AppProperties.java`

## Phase 2: User Story 1 (P1) 🎯 MVP

- [X] T002 [US1] Kiểm thử `ProductAdminTests.java`
- [X] T003 [US1] Danh mục, món, size, tùy chọn trong `model/`, `repository/`, `mapper/`, `dto/request/`, `dto/response/`, `controller/`, interface `service/` và implementation `service/impl/`
- [X] T004 [P] [US1] Kiểm thử và interface `service/MediaService.java`, implementation `service/impl/MediaServiceImpl.java`, `controller/MediaController.java`, DTO theo tầng
- [X] T005 [US1] Nhân bản, sắp xếp, chống ghi đè

## Phase 3: User Story 2 (P1)

- [X] T006 [US2] Kiểm thử `RecipeTests.java` với giá vốn mẫu
- [X] T007 [US2] Interface `service/RecipeService.java`, implementation `service/impl/RecipeServiceImpl.java`, `controller/RecipeController.java` cùng entity, repository, mapper, DTO theo tầng

## Phase 4: User Story 3 (P2)

- [X] T008 [US3] Kiểm thử `PromotionAdminTests.java`
- [X] T009 [US3] Interface `service/PromotionService.java`, implementation `service/impl/PromotionServiceImpl.java`, controller và dữ liệu theo tầng; lớp kiểm tra `rule` thuần trong `utils/` theo loại, dùng chung với 005

## Phase 5: Polish

- [X] T010 Chạy toàn bộ kiểm thử, Swagger
