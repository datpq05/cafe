# Implementation Plan: Nhân viên, phân quyền, ca và chấm công

**Branch**: `008-hr` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

Nhân viên, vai trò, ca và chấm công dùng package theo tầng (ROADMAP §4, D19):
`model/`, `repository/`, `mapper/`, `dto/request/`, `dto/response/`, `controller/`,
interface `service/` và implementation `service/impl/`; `AttendanceCalculator` thuần trong `utils/`,
bảo mật trong `configuration/`, enum trong `common/enums/`.

## V12__hr.sql

- `employees.must_change_password boolean NOT NULL DEFAULT false`.
- `attendances.missing_minutes int NOT NULL DEFAULT 0`, `outside_shift boolean NOT NULL DEFAULT false`, `ip inet`.
- Trigger: không đổi `shift_assignments.employee_id`, giờ ca khi đã có chấm công; không xếp ca trùng `leave_requests` đã duyệt
  (mã `ON_LEAVE`).
- Cài đặt `attendance.allowed_ips = []`, `attendance.early_minutes = 60`.
- Kiểm thử `database/tests/09_hr.sql`, `GRANT`.

## Constitution Check

Đạt: băm mật khẩu và PIN, quyền ở máy chủ, lương qua RLS, nhật ký, kiểm thử biên giờ.

## API

| Method, path | Quyền |
|---|---|
| GET, POST, PUT `/api/admin/employees`; POST `/{id}/reset-password`, `/{id}/terminate` | `USER_MANAGE` |
| GET, POST `/api/admin/employees/{id}/compensations` | `PAYROLL_FINALIZE` |
| GET, POST, PUT `/api/admin/roles`; GET `/api/admin/permissions` | `USER_MANAGE` |
| GET `/api/admin/schedule?week`; PUT `/api/admin/schedule/cells`; POST `/copy-week`, `/publish` | `SHIFT_MANAGE` |
| CRUD `/api/admin/shift-templates` | `SHIFT_MANAGE` |
| GET `/api/admin/swaps`, POST `/{id}/approve`, `/{id}/reject` | `SHIFT_MANAGE` |
| GET `/api/admin/leaves`, POST `/{id}/approve`, `/{id}/reject` | `SHIFT_MANAGE` |
| GET `/api/admin/attendances?date`; PATCH `/{id}`; POST `/approve-day`, `/{id}/overtime` | `SHIFT_MANAGE` |
| GET `/api/me/schedule`, `/api/me/attendances`; POST `/api/me/check-in`, `/check-out` | nhân viên |
| POST `/api/me/swaps`, `/{id}/accept`, `/{id}/decline`, `/{id}/cancel` | nhân viên |
| POST `/api/me/leaves`; PUT `/api/me/password`, `/api/me/pin` | nhân viên |

`cells`: `{employeeId, date, templateCode | null}`; `null` là hủy ca. Dùng hàm `assign_shift` sẵn có.

## Chỗ dễ sai

- `missing_minutes` tính khi chấm ra và khi sửa giờ: phút trễ (D18) cộng phút về sớm; phần làm ngoài ca không bù.
- Chữ tắt của ca lấy từ `shift_templates`, không ghi cứng S, C, T.
- Đổi mật khẩu bắt buộc: token hợp lệ nhưng mọi API khác trả 403 `PASSWORD_CHANGE_REQUIRED`.
- Mức lương mới: cập nhật `valid_to` cũ và thêm mới trong một transaction, cập nhật trước để không vướng ràng buộc chồng.

## Complexity Tracking

Không có vi phạm.
