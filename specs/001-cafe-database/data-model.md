# Data Model

Định nghĩa đầy đủ nằm trong `database/migrations/`. Tài liệu này mô tả quan hệ và nơi lưu theo màn.

## Quan hệ chính

```mermaid
erDiagram
  categories ||--o{ products : co
  products ||--o{ product_variants : co
  product_variants ||--o{ recipe_items : cong_thuc
  ingredients ||--o{ recipe_items : dung
  cafe_tables ||--o{ orders : phuc_vu
  customers ||--o{ orders : dat
  orders ||--o{ order_items : gom
  order_items ||--o{ order_item_options : tuy_chon
  orders ||--o{ order_discounts : giam
  promotions ||--o{ order_discounts : ap_dung
  orders ||--o{ payments : thu
  payments ||--o{ payment_refunds : hoan
  cash_shifts ||--o{ payments : vao_ket
  customers ||--o{ points_ledger : diem
  order_items ||--o{ stock_movements : tru_kho
  stock_documents ||--o{ stock_document_lines : gom
  stock_document_lines ||--o{ stock_movements : ghi
  employees ||--o{ shift_assignments : lam
  shift_assignments ||--o| attendances : cham_cong
  payroll_periods ||--o{ payslips : gom
  employees ||--o{ payslips : nhan
```

## Trạng thái

- Đơn: `PENDING → CONFIRMED → PREPARING → READY → COMPLETED`; hủy được trước `COMPLETED`.
- Thanh toán của đơn do hệ thống tính: `UNPAID`, `PENDING`, `PAID`, `FAILED`, `REFUNDED`.
  Hoàn một phần vẫn là `PAID`.
- Phiếu kho: `DRAFT → SUBMITTED → POSTED`. Ca két: `OPEN → CLOSED → APPROVED`.
  Kỳ lương: `DRAFT → FINALIZED → PAID`.

## Nơi lưu theo màn canvas

| Nhóm màn | Bảng và view |
|---|---|
| Mở ca, chốt ca, ca két | `cash_shifts`, `expected_cash()` |
| POS, tách đơn, đơn, gọi số | `orders`, `order_items`, `order_item_options`, `order_discounts`, `order_status_history` |
| Sơ đồ bàn, đặt bàn | `areas`, `cafe_tables`, `table_reservations`, `order_table_moves`, `v_table_status` |
| Pha chế | `v_kitchen_queue` |
| Thanh toán, hóa đơn, hoàn tiền | `payments`, `payment_refunds` |
| Khách: đăng nhập, tài khoản | `customers`, `otp_codes` |
| Khách: yêu thích, thông báo, đánh giá | `customer_favorites`, `notifications`, `product_reviews` |
| Tích điểm, đổi quà, khách hàng | `membership_tiers`, `points_ledger`, `rewards`, `reward_redemptions` |
| Món, danh mục, topping | `categories`, `products`, `product_variants`, `option_groups`, `option_values` |
| Khuyến mãi | `promotions`, `promotion_products`, `promotion_categories` |
| Tồn kho, nhập, kiểm, hủy | `ingredients`, `purchase_units`, `stock_documents`, `stock_document_lines`, `stock_movements`, `v_stock_status` |
| Công thức, giá vốn | `recipe_items`, `option_recipe_items`, `option_scales`, `v_recipe_cost` |
| Nhà cung cấp, công nợ | `suppliers`, `v_supplier_debt` |
| Nhân viên, phân quyền | `employees`, `roles`, `permissions`, `role_permissions`, `employee_roles` |
| Xếp ca, đổi ca, nghỉ phép | `shift_templates`, `shift_assignments`, `shift_swap_requests`, `leave_requests` |
| Chấm công | `attendances` |
| Lương, phiếu lương, tạm ứng | `compensations`, `payroll_periods`, `payslips`, `cash_transactions` nhóm `ADVANCE` |
| Tổng quan, doanh thu, hiệu quả món | `v_daily_sales`, `v_hourly_orders`, `v_payment_methods`, `v_product_performance` |
| Lãi lỗ | `v_profit_report` |
| Thu chi | `cash_transactions`, `expense_categories` |
| Hóa đơn điện tử | `einvoices` |
| Nhật ký, cài đặt | `audit_log`, `settings` |
