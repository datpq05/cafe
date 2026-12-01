# Implementation Plan: Quản trị thực đơn, công thức và khuyến mãi

**Branch**: `006-menu-admin` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

Mở rộng thực đơn, công thức, khuyến mãi và media theo tầng (ROADMAP §4, D19):
`model/`, `repository/`, `mapper/`, `dto/request/`, `dto/response/`, `controller/`,
interface `service/` và implementation `service/impl/`; enum trong `common/enums/`,
cấu hình trong `configuration/`, kiểm tra `rule` thuần trong `utils/`.
Không cần migration: dùng `products.updated_at` làm phiên bản cho `STALE_DATA`.

## Constitution Check

Đạt: ngừng bán thay cho xóa, giá số nguyên, nhật ký sẵn ở trigger, quyền ở service.

## API (`/api/admin`, quyền `PRODUCT_MANAGE`)

| Method, path | Ghi chú |
|---|---|
| GET, POST, PUT `/categories`; PUT `/categories/order` | |
| GET `/products?status&categoryId&q&page` | gồm ngừng bán, kèm giá vốn và phần trăm vốn từ `v_recipe_cost` |
| GET, POST, PUT `/products/{id}`; POST `/products/{id}/duplicate`; PATCH `/products/{id}/status` | PUT nhận `updatedAt` |
| DELETE `/products/{id}` | chỉ khi chưa có đơn |
| GET, POST, PUT `/option-groups`, `/option-values` | |
| GET, PUT `/variants/{id}/recipe` | thay toàn bộ |
| GET, PUT `/option-values/{id}/recipe` | gồm `option_recipe_items` và `option_scales` |
| GET, POST, PUT `/promotions/{id}`; PATCH `/promotions/{id}/active` | |
| POST `/media` (multipart) | trả URL; GET `/media/{file}` công khai, `X-Content-Type-Options: nosniff` |

## Chỗ dễ sai

- Không xóa rồi tạo lại `product_variants` khi sửa: đơn cũ trỏ tới. So khớp theo mã, dòng bỏ đi thì `is_active = false`.
- `updated_at` của Java và PostgreSQL khác độ chính xác: so bằng chuỗi ISO lấy từ chính API.
- Tên file tải lên không dùng lại; chặn đường dẫn có `..`; thư mục là volume `cafe-media` trong `docker-compose.yml`.
- `promotions.used_count` do trigger quản lý, không ánh xạ ghi.

## Complexity Tracking

Không có vi phạm.
