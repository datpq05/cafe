# Implementation Plan: Tính lương

**Branch**: `009-payroll` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

Lương dùng package theo tầng (ROADMAP §4, D19): `model/`, `repository/`, `mapper/`,
`dto/request/`, `dto/response/`, `controller/`, interface `service/PayrollService` và
implementation `service/impl/PayrollServiceImpl`; enum trong `common/enums/`.
`utils/PayrollCalculator` thuần; xuất Excel bằng POI qua `utils/ExcelWriter`.
Phụ thuộc 008 và interface `service/CashTransactionWriter`, implementation `service/impl/CashTransactionWriterImpl` của 007.

## Constitution Check

Đạt: lớp tính riêng, số nguyên sau làm tròn, RLS và quyền chủ quán, kiểm thử bằng số mẫu.

## Công thức

| Khoản | MONTHLY | HOURLY | PER_SHIFT |
|---|---|---|---|
| Lương công | `amount x ngày công / standard_days`, ngày công tối đa `standard_days` | `amount x giờ theo ca của các ca đã làm` | `amount x số ca đã làm` |
| Đơn giá giờ | `amount / standard_days / 8` | `amount` | `amount / giờ của ca` |
| Tăng ca | `đơn giá giờ x phút tăng ca / 60 x overtime_percent / 100` | như bên | như bên |
| Giờ thiếu | `đơn giá giờ x missing_minutes / 60` | như bên | như bên |
| Phụ cấp | `compensations.allowance`, chia theo ngày khi đổi mức giữa tháng | như bên | như bên |
| Bảo hiểm | `amount x payroll.insurance_employee_percent`, chỉ khi `has_insurance` | 0 nếu không tham gia | 0 |
| Bảo hiểm quán đóng | `amount x payroll.insurance_employer_percent` | như bên | như bên |
| Tạm ứng | tổng phiếu `ADVANCE` chi trừ đảo trong tháng của người đó | như bên | như bên |

Ngày công = số ngày có chấm công `APPROVED` cộng ngày nghỉ phép `PAID` đã duyệt. Nhiều ca trong một ngày tính một ngày công
với MONTHLY; phần ca thứ hai là tăng ca nếu được duyệt. Công ngoài ca không tính nếu chưa duyệt tăng ca.

## API

| Method, path | Quyền |
|---|---|
| GET, POST `/api/admin/payrolls` | `PAYROLL_VIEW`, `PAYROLL_FINALIZE` |
| GET `/api/admin/payrolls/{id}` | `PAYROLL_VIEW` |
| POST `/api/admin/payrolls/{id}/calculate`, `/finalize`, `/pay` | `PAYROLL_FINALIZE` |
| PATCH `/api/admin/payslips/{id}` | `PAYROLL_FINALIZE`; chỉ `bonus`, `incomeTax` |
| GET `/api/admin/payrolls/{id}/excel` | `PAYROLL_VIEW` |
| POST `/api/admin/employees/{id}/advances` | `PAYROLL_FINALIZE` |
| GET `/api/me/payslips`; POST `/api/me/payslips/{id}/confirm` | nhân viên |

## Chỗ dễ sai

- Người dùng có `PAYROLL_FINALIZE` mới ghi được `payslips` do RLS; chạy dưới người đăng nhập, không dùng tài khoản khác.
- Nhân viên xác nhận phiếu sau khi chốt: trigger khóa sửa và RLS chặn. Cần migration V14 thêm hàm
  `confirm_payslip(id)` `SECURITY DEFINER` chỉ đặt `confirmed_at` cho phiếu của chính mình và cho phép trigger bỏ qua đúng cột này.
- Ô Excel bắt đầu bằng `=`, `+`, `-`, `@` phải ghi dạng chuỗi.
- Trả lương dùng một transaction, khóa kỳ lương trước.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| Hàm `SECURITY DEFINER` | Nhân viên chỉ được đặt một cột trên phiếu đã khóa | Cấp quyền sửa phiếu cho nhân viên phá nguyên tắc V |
