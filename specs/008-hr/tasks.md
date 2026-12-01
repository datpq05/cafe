# Tasks: Nhân viên, phân quyền, ca và chấm công

**Input**: `specs/008-hr/`. **Tests**: bắt buộc.

## Phase 1: Foundational

- [ ] T001 `database/migrations/V12__hr.sql` và `database/tests/09_hr.sql`

## Phase 2: User Story 1 (P1) 🎯 MVP

- [ ] T002 [US1] Kiểm thử `EmployeeTests.java`
- [ ] T003 [US1] Interface `service/EmployeeService.java`, implementation `service/impl/EmployeeServiceImpl.java`, controller và dữ liệu nhân viên theo tầng, đổi mật khẩu, PIN
- [ ] T004 [US1] Interface `service/RoleService.java`, implementation `service/impl/RoleServiceImpl.java`, controller và dữ liệu vai trò theo tầng và chặn mất quản trị cuối

## Phase 3: User Story 2 (P1)

- [ ] T005 [US2] Kiểm thử `ScheduleTests.java`
- [ ] T006 [US2] Interface `service/ShiftService.java`, implementation `service/impl/ShiftServiceImpl.java`, controller và dữ liệu ca theo tầng: xếp, chép, công bố, cảnh báo thiếu người
- [ ] T007 [US2] Đổi ca, nghỉ phép

## Phase 4: User Story 3 (P1)

- [ ] T008 [P] [US3] Kiểm thử biên giờ `AttendanceCalculatorTests.java`
- [ ] T009 [US3] Interface `service/AttendanceService.java`, implementation `service/impl/AttendanceServiceImpl.java`, controller và dữ liệu chấm công theo tầng, `utils/AttendanceCalculator.java`
- [ ] T010 [US3] Duyệt ngày, sửa công, tăng ca; nối `clockIn` của 004

## Phase 5: Polish

- [ ] T011 Chạy toàn bộ kiểm thử, Swagger
