# Implementation Plan: Thu chi, báo cáo, hóa đơn điện tử, cài đặt, nhật ký

**Branch**: `010-finance-reports` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

Báo cáo, thu chi, hóa đơn điện tử, cài đặt và nhật ký dùng package theo tầng (ROADMAP §4, D19):
`model/`, `mapper/`, `dto/request/`, `dto/response/`, `controller/`, interface `service/` và
implementation `service/impl/`; enum trong `common/enums/`, cấu hình trong `configuration/`.
`repository/` đọc bằng `JdbcClient`; tác vụ mô phỏng trong `service/impl/`, xuất Excel thuần qua `utils/ExcelWriter`.
Không cần migration.

## Constitution Check

Đạt: số liệu từ chứng từ gốc, phiếu chỉ thêm, quyền và RLS, kiểm thử đối soát.

## API (`/api/admin`)

| Method, path | Quyền |
|---|---|
| GET `/dashboard` | `SHIFT_MANAGE` hoặc `REPORT_VIEW` |
| GET `/orders?…` | `REPORT_VIEW` hoặc `ORDER_CREATE` |
| GET `/reports/sales?from&to&groupBy=day\|month\|category\|channel\|method\|cashier` | `REPORT_VIEW` |
| GET `/reports/products?from&to`, `/reports/customers`, `/reports/profit?month` | `REPORT_VIEW` |
| GET `/reports/{name}/excel` | như báo cáo tương ứng |
| GET `/cash-shifts?from&to` | `CASH_APPROVE` |
| GET, POST `/cash-transactions`; POST `/{id}/reverse`; GET `/funds` | `REPORT_VIEW` |
| GET `/einvoices`; POST `/orders/{id}/einvoice`, `/einvoices/{id}/retry`, `/adjust` | `REPORT_VIEW`; thu ngân yêu cầu hóa đơn qua `/api/pos/orders/{id}/einvoice` với `ORDER_PAYMENT` |
| GET, PUT `/settings` | `USER_MANAGE` |
| GET `/audit-logs?module&employeeId&from&to&page` | `REPORT_VIEW` |

## Quy tắc số liệu

- Doanh thu theo `orders.business_date`, dùng `v_order_revenue`. Theo hình thức: thu trừ hoàn theo hình thức hoàn.
- Theo danh mục: phân bổ giảm giá và hoàn của đơn theo tỷ trọng `line_total`, phần dư làm tròn vào dòng lớn nhất, để tổng khớp.
- Số dư quỹ: tiền mặt = thu mặt − hoàn mặt + phiếu thu − phiếu chi; tương tự ngân hàng với hình thức còn lại. Số dư đầu là
  một phiếu `TRANSFER`.
- Lãi lỗ dùng `v_profit_report` (đã kiểm tra quyền).
- Bốn nhóm món: bán từ trung vị trở lên và lãi từ trung vị trở lên là Ngôi sao; lãi cao bán ít là Tiềm năng; bán nhiều lãi
  thấp là Kéo khách; còn lại Cân nhắc bỏ. Dưới 4 món thì không phân nhóm.

## Chỗ dễ sai

- Dùng `generate_series` để có ngày 0 đơn.
- Không ghép chuỗi SQL từ `groupBy`; ánh xạ enum sang câu cố định.
- `cash_transactions` bị RLS với phiếu có `employee_id`: tổng quỹ phải tính bằng hàm `SECURITY DEFINER` chỉ trả tổng, nếu cần
  thì thêm migration V15; người xem là chủ quán nên thường không vướng.
- Hóa đơn mô phỏng: số dạng `MP` + số thứ tự, không giống số thật; số tiền = tổng trừ hoàn.

## Complexity Tracking

Không có vi phạm.
