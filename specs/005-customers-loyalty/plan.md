# Implementation Plan: Khách hàng, điểm và áp dụng ưu đãi

**Branch**: `005-customers-loyalty` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

Khách hàng, điểm, ưu đãi, thông báo và đánh giá dùng package theo tầng (ROADMAP §4, D19):
`model/`, `repository/`, `mapper/`, `dto/request/`, `dto/response/`, `controller/`,
interface `service/` và implementation `service/impl/`. `DiscountCalculator` thuần trong `utils/`;
JWT và bảo mật trong `configuration/`, enum trong `common/enums/`.

## Constitution Check

Đạt: tính ưu đãi tách lớp thuần, tiền số nguyên, luật hết hạn và hết lượt ở database, kiểm thử đồng thời, dữ liệu
khách tách theo chủ sở hữu.

## V13__customer_auth.sql

- `otp_codes.request_ip inet`; chỉ mục theo `phone, created_at`.
- `customers.failed_logins`, `login_locked_until`; bỏ khỏi nhật ký.
- Chính sách RLS không dùng cho khách; kiểm tra chủ sở hữu ở service bằng truy vấn có `customer_id`.
- `GRANT` tương ứng và `database/tests/10_customer_auth.sql`.

## API

| Method, path | Quyền |
|---|---|
| POST `/api/customer/auth/otp`, `/otp/verify`, `/login`, `/password/reset` | không |
| GET, PATCH `/api/customer/me`; PUT `/api/customer/me/password` | khách |
| GET `/api/customer/orders`, `/orders/{id}`; POST `/orders/{id}/reorder`, `/orders/claim` | khách |
| GET `/api/customer/loyalty`, `/loyalty/history`, `/rewards`; POST `/rewards/{id}/redeem`; GET `/vouchers` | khách |
| GET, PUT, DELETE `/api/customer/favorites/{productId}` | khách |
| GET `/api/customer/notifications`; POST `/notifications/read` | khách |
| POST `/api/customer/reviews` | khách |
| POST, DELETE `/api/public/orders/{guestToken}/promotion`; POST `/points`, `/voucher` | chủ đơn |
| PUT `/api/pos/orders/{id}/customer` | `ORDER_CREATE` |
| GET `/api/pos/customers?q`; POST `/api/pos/customers` | `ORDER_CREATE` |
| POST, DELETE `/api/pos/orders/{id}/promotion`; POST `/points`, `/voucher` | `ORDER_CREATE` |
| GET `/api/pos/orders/{id}/promotions/available` | `ORDER_CREATE` |
| GET `/api/admin/customers`, `/{id}`; POST `/{id}/points` | `PRODUCT_MANAGE` |
| CRUD `/api/admin/rewards`; GET, PUT `/api/admin/tiers` | `PRODUCT_MANAGE` |

## Cách tính ưu đãi (`utils/DiscountCalculator`)

| Loại | `rule` | Số tiền giảm |
|---|---|---|
| `PERCENT`, `FIXED` | không | database tính; lớp Java tính trùng để hiển thị trước |
| `BUY_X_GET_Y` | `{"buy":2,"get":1}` | với mỗi nhóm đủ X+Y đơn vị trong món áp dụng, giảm Y đơn vị rẻ nhất, tính cả tùy chọn |
| `FREE_TOPPING` | `{"max":1}` | tổng giá topping đắt nhất, tối đa `max` đơn vị |
| `FREE_DRINK` | `{"max":1}` | món rẻ nhất trong nhóm áp dụng, không gồm topping |
| `COMBO` | `{"price":89000,"groups":[[variantId...],[variantId...]]}` | với mỗi bộ đủ nhóm: tổng giá bộ trừ `price`, không âm |

Luôn chặn bởi `max_discount` và tổng món áp dụng. Phần trăm làm tròn xuống, trùng database.
`BUY_X_GET_Y`, `FREE_*`, `COMBO` không được database tính lại khi sửa món: service phải gỡ và áp lại sau mỗi lần sửa món,
nếu không còn đủ điều kiện thì gỡ và báo cho máy khách.

## Chỗ dễ sai

- Áp mã: khóa đơn trước, database khóa khuyến mãi sau. Không khóa ngược.
- Gắn khách, thêm `TIER`, áp mã trong một transaction.
- Đổi điểm trên đơn làm ngay trước thanh toán (D08); báo rõ không gỡ được.
- So sánh OTP bằng BCrypt; tăng `attempts` trong transaction riêng để không bị rollback khi sai.
- `award_points` đã có ở database, không cộng điểm ở Java.

## Complexity Tracking

Không có vi phạm.
