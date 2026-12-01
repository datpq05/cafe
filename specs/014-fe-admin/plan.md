# Implementation Plan: Trang quản trị

**Branch**: `014-fe-admin` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

Màn trong `pages/admin/` dùng bảng, form, hộp xác nhận chung của 011.

## Constitution Check

Đạt: form bằng React Hook Form và Zod, dữ liệu qua TanStack Query, đủ trạng thái, biểu đồ có bảng thay thế.

## Màn và API (`/api/admin`)

| Route | Canvas | API | Quyền hiện menu |
|---|---|---|---|
| `/admin` | Dashboard | `dashboard` | `SHIFT_MANAGE` |
| `/admin/orders` | AdminOrders | `orders` | `ORDER_CREATE` |
| `/admin/customers` | Customers | `customers`, `rewards`, `tiers` | `PRODUCT_MANAGE` |
| `/admin/products`, `/:id` | Products, ProductForm | `products`, `media` | `PRODUCT_MANAGE` |
| `/admin/options` | Options | `categories`, `option-groups` | `PRODUCT_MANAGE` |
| `/admin/recipes` | Recipes | `variants/{id}/recipe` | `PRODUCT_MANAGE` |
| `/admin/promotions` | Promotions | `promotions` | `PRODUCT_MANAGE` |
| `/admin/inventory` | Stock | `ingredients` | `STOCK_MANAGE` |
| `/admin/receipts`, `/stocktakes`, `/waste` | Receipt, Stocktake, Waste | `stock-documents` | `STOCK_MANAGE` |
| `/admin/suppliers` | Suppliers | `suppliers` | `STOCK_MANAGE` |
| `/admin/employees` | Staff | `employees` | `USER_MANAGE` |
| `/admin/shifts` | Schedule | `schedule`, `swaps`, `leaves` | `SHIFT_MANAGE` |
| `/admin/attendance` | Attendance | `attendances` | `SHIFT_MANAGE` |
| `/admin/payroll`, `/:id/:slip` | Payroll, Payslip | `payrolls` | `PAYROLL_VIEW` |
| `/admin/roles` | Roles | `roles` | `USER_MANAGE` |
| `/admin/reports/sales` | Revenue | `reports/sales` | `REPORT_VIEW` |
| `/admin/reports/profit` | Profit | `reports/profit` | `REPORT_VIEW` |
| `/admin/reports/products` | MenuReport | `reports/products` | `REPORT_VIEW` |
| `/admin/cashbook` | Cashbook | `cash-transactions` | `REPORT_VIEW` |
| `/admin/cash-shifts` | ShiftReport | `cash-shifts` | `CASH_APPROVE` |
| `/admin/einvoices` | EInvoice | `einvoices` | `REPORT_VIEW` |
| `/admin/audit-logs` | AuditLog | `audit-logs` | `REPORT_VIEW` |
| `/admin/settings` | Settings | `settings` | `USER_MANAGE` |

## Chỗ dễ sai

- Ô ca trên canvas xoay vòng S, C, T khi bấm: thay bằng hộp chọn để bàn phím và trình đọc màn hình dùng được.
- Bảng phân quyền là ba trạng thái: không, có, cần PIN.
- Chart: cột một màu, có số, trục bắt đầu từ 0.
- Xuất file: tải bằng token trong tiêu đề, không đặt token vào URL.

## Complexity Tracking

Không có vi phạm.
