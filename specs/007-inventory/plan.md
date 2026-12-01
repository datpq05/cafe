# Implementation Plan: Kho hàng và nhà cung cấp

**Branch**: `007-inventory` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

Kho và nhà cung cấp dùng package theo tầng (ROADMAP §4, D19): `model/`, `repository/`, `mapper/`,
`dto/request/`, `dto/response/`, `controller/`, interface `service/` và implementation `service/impl/`;
enum trong `common/enums/`. Dùng phiếu chi của 010 nếu đã có; nếu chưa, ghi thẳng `cash_transactions` qua
interface `service/CashTransactionWriter` và implementation `service/impl/CashTransactionWriterImpl`
do tính năng này tạo và 010 dùng lại. Không cần migration.

## Constitution Check

Đạt: sổ chỉ thêm, tiền số nguyên, quyền lập và duyệt tách riêng, kiểm thử đối soát.

## API (`/api/admin`)

| Method, path | Quyền |
|---|---|
| GET `/ingredients?state&kind&q&page`, `/{id}`, `/{id}/movements` | `STOCK_MANAGE` |
| POST, PUT `/ingredients`; PUT `/ingredients/{id}/purchase-units` | `STOCK_MANAGE` |
| GET `/ingredients/suggestions` | `STOCK_MANAGE` |
| GET `/stock-documents?kind&status&from&to`, `/{id}` | `STOCK_MANAGE` |
| POST, PUT `/stock-documents` | `STOCK_MANAGE`; PUT thay toàn bộ dòng khi còn nháp |
| POST `/stock-documents/{id}/submit` | `STOCK_MANAGE` |
| POST `/stock-documents/{id}/post` | `RECEIPT`: `STOCK_MANAGE`; loại khác: `STOCK_APPROVE` |
| POST `/stock-documents/{id}/cancel` | `STOCK_MANAGE` |
| GET `/stock/waste-report?month` | `STOCK_MANAGE` |
| CRUD `/suppliers`; GET `/suppliers/debts`; POST `/suppliers/{id}/payments` | `STOCK_MANAGE` |

`post` phiếu nhập nhận `{payNow?, fund?, cashShiftId?}`. Nhân viên pha chế chỉ có `STOCK_MANAGE` qua PIN: API lập phiếu kiểm,
hủy nhận `approvalToken` thay cho quyền trực tiếp.

## Chỗ dễ sai

- PUT phiếu `COUNT` không được xóa và thêm lại dòng không đổi, vì `system_quantity` chốt lúc thêm. So khớp theo mã dòng.
- Trả nhà cung cấp bằng tiền két phải có ca mở.
- Định mức hao hụt = (hủy + kiểm thiếu) / lượng dùng trong kỳ, so với `waste_limit_percent`.

## Complexity Tracking

Không có vi phạm.
