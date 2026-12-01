# Tasks: Thu chi, báo cáo, hóa đơn điện tử, cài đặt, nhật ký

**Input**: `specs/010-finance-reports/`. **Tests**: bắt buộc cho số liệu.

## Phase 1: Foundational

- [X] T001 Bộ dữ liệu đối soát trong `support/ReportFixtures.java`
- [X] T002 Xuất Excel dùng chung `utils/ExcelWriter.java`, chống công thức

## Phase 2: User Story 1 (P1) 🎯 MVP

- [X] T003 [US1] Kiểm thử `SalesReportTests.java`
- [X] T004 [US1] Báo cáo doanh thu, món, khách, tổng quan, đơn quản trị: truy vấn `JdbcClient` trong `repository/`, interface `service/`, implementation `service/impl/`, `controller/`, `mapper/`, `dto/request/`, `dto/response/`

## Phase 3: User Story 2 (P1)

- [X] T005 [US2] Kiểm thử `CashbookTests.java`, `ProfitTests.java`
- [X] T006 [US2] Thu chi, đảo, quỹ; lãi lỗ; danh sách ca két trong `model/`, `repository/`, `mapper/`, `dto/request/`, `dto/response/`, `controller/`, interface `service/` và implementation `service/impl/`

## Phase 4: User Story 4 (P2)

- [X] T007 [US4] Kiểm thử và cài đặt, nhật ký trong `model/`, `repository/`, `mapper/`, `dto/request/`, `dto/response/`, `controller/`, interface `service/` và implementation `service/impl/`

## Phase 5: User Story 3 (P3)

- [X] T008 [US3] Kiểm thử và hóa đơn điện tử trong `model/`, `repository/`, `mapper/`, `dto/request/`, `dto/response/`, `controller/`, interface `service/` và implementation `service/impl/` cùng tác vụ mô phỏng trong `service/impl/`

## Phase 6: Polish

- [X] T009 Chạy toàn bộ kiểm thử, đo báo cáo 12 tháng
