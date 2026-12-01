# Implementation Plan: Đơn hàng, bàn và pha chế

**Branch**: `003-orders` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

V11 vá nền; thêm nghiệp vụ duyệt PIN, bàn, đơn, pha chế và realtime vào các package theo tầng (ROADMAP §4, D19).

## Technical Context

Java 21, Spring Boot 4.1.3, PostgreSQL 16, Testcontainers. Không thêm thư viện.

## Constitution Check

| Nguyên tắc | Cách đáp ứng |
|---|---|
| I | Service giữ luật, controller mỏng, DTO class, MapStruct |
| II | Giá lấy từ database; nhật ký có nhân viên, khách, người duyệt |
| III | Chỉ gọi chuyển trạng thái hợp lệ; trigger là chốt chặn cuối |
| IV | Kiểm thử tích hợp và đồng thời cho tạo đơn, pha, duyệt |
| V | Quyền ở service, mã duyệt một lần, `typ` trong token |
| VI | Không có giao diện |

## V11__orders_foundation.sql

- `employees`: `failed_logins int`, `login_locked_until timestamptz`, `failed_pins int`, `pin_locked_until timestamptz`.
- `current_customer_id()`; `audit_log.customer_id`; thay `audit_row()` để ghi khách và bỏ các cột đếm sai khỏi nhật ký.
- `order_status_history.changed_by_customer bigint REFERENCES customers`; cập nhật `orders_after()`.
- `orders.guest_token uuid NOT NULL DEFAULT gen_random_uuid() UNIQUE`; không đưa vào nhật ký.
- `order_items.cancel_reason text`, `cancel_approved_by bigint REFERENCES employees`; CHECK món `CANCELLED` phải có lý do;
  thay `order_items_guard()`: món đã trừ kho thì `require_permission(NEW.cancel_approved_by, 'ORDER_CANCEL')`.
- `approval_tokens(id uuid, approver_id, requester_id, permission_code, target text, expires_at, used_at)`.
- `request_keys(key uuid, actor text, endpoint text, body_hash text, status int, response jsonb, created_at, PRIMARY KEY (key, actor, endpoint))`.
- Cài đặt: `order.takeaway_prepaid = true`, `order.web_expire_minutes = 30`, `payment.vnpay_expire_minutes = 15`.
- `GRANT` cho `cafe_app`; không cấp `DELETE`. Sửa kiểm thử SQL hiện có nếu chữ ký hàm đổi; thêm `database/tests/08_orders_foundation.sql`.

## API

| Method, path | Quyền | Ghi chú |
|---|---|---|
| POST `/api/pos/approvals` | đã đăng nhập | `{employeeCode, pin, permission, target}` → `approvalToken` |
| GET `/api/pos/tables` | `ORDER_CREATE` | `v_table_status` kèm đơn mở |
| POST `/api/pos/tables/{id}/clean` | `ORDER_CREATE` | |
| GET, POST, PATCH `/api/pos/reservations` | `ORDER_CREATE` | trạng thái `BOOKED → SEATED, NO_SHOW, CANCELLED` |
| POST `/api/pos/orders` | `ORDER_CREATE` | `{channel, tableId?, customerId?, guestName?, guestPhone?, note?, items[]}` |
| GET `/api/pos/orders?status&channel&date&q&page` | `ORDER_CREATE` hoặc `KITCHEN_UPDATE` | |
| GET `/api/pos/orders/{id}` | như trên | món, tùy chọn, lịch sử, thanh toán |
| POST `/api/pos/orders/{id}/items` | `ORDER_CREATE` | |
| PATCH, DELETE `/api/pos/orders/{id}/items/{itemId}` | `ORDER_CREATE` | số lượng, ghi chú |
| POST `/api/pos/orders/{id}/items/{itemId}/cancel` | `ORDER_CREATE` | `{reason, approvalToken?}` |
| POST `/api/pos/orders/{id}/items/{itemId}/start` | `KITCHEN_UPDATE` | món thêm sau |
| POST `/api/pos/orders/{id}/{confirm,complete}` | `ORDER_CREATE` | D01, D02 |
| POST `/api/pos/orders/{id}/{start,ready}` | `KITCHEN_UPDATE` | |
| POST `/api/pos/orders/{id}/cancel` | `ORDER_CREATE` | `{reason, approvalToken?}` |
| POST `/api/pos/orders/{id}/move` | `ORDER_CREATE` | `{tableId}`; 409 `TABLE_UNAVAILABLE` nếu bàn đích có đơn mở, chờ dọn, đặt chỗ `SEATED` chưa hết giờ, hoặc `BOOKED` bắt đầu trong 60 phút tới (hằng số `RESERVATION_GUARD`). Bàn cũ hết đơn mở thì chuyển sang chờ dọn |
| POST `/api/pos/orders/{id}/split` | `ORDER_CREATE` | `{itemIds[], parts[{itemId, quantity}]}`, cần ít nhất một; `itemIds` tách nguyên dòng, `parts` tách một phần số lượng: giảm dòng cũ, thêm dòng mới cùng tùy chọn. Chỉ đơn `PENDING`, `CONFIRMED` chưa thu, món còn `QUEUED` |
| POST `/api/pos/orders/{id}/merge` | `ORDER_CREATE` | `{fromOrderId}`; món gộp vào đơn `PREPARING` vẫn ở `QUEUED`, bếp bắt đầu riêng |
| GET `/api/pos/kitchen?station` | `KITCHEN_UPDATE` | `v_kitchen_queue`, nhóm theo đơn |
| GET `/api/public/tables/{qrToken}` | không | tên bàn, khu vực |
| POST `/api/public/orders` | không hoặc khách | `{channel, qrToken?, pickupAt?, guestName?, guestPhone?, items[], expectedTotal?}` |
| GET `/api/public/orders/{guestToken}` | không | trạng thái, số gọi, số đơn trước, món |
| POST `/api/public/orders/{guestToken}/items` | không | D03 |
| GET `/api/public/queue` | không | `{serving[], preparing[]}` |

`items[]`: `{variantId, quantity, note?, optionValueIds[]}`. Dịch vụ kiểm tra `min_select`, `max_select`.

## Cấu trúc

```text
com/artisan/cafe/
├── common/enums/  OrderStatus và các enum nghiệp vụ, ErrorCode
├── configuration/ JWT (typ, khách), SessionContextTransactionManager, IdempotencyFilter, giới hạn IP
├── controller/    ApprovalController, OrderController, PublicOrderController, TableController, KitchenController
├── dto/request/, dto/response/
├── exception/, mapper/
├── model/         CafeTable, TableReservation, Order, OrderItem, OrderItemOption
├── repository/    repository cho duyệt PIN, bàn, đơn và pha chế
├── service/       ApprovalService, TableService, OrderService, OrderSplitService, PublicOrderService, KitchenService
├── service/impl/  *ServiceImpl, OrderWorkflow (chuyển trạng thái), ExpireOrdersJob, AfterCommitPublisher,
│                  xử lý idempotency và duyệt PIN
└── utils/         hàm thuần
```

Service tách interface và implementation `@Service`, `@Transactional`; controller mỏng dùng `@RequestMapping`
cho tiền tố URL, không chia thư mục POS/admin. Kiểm thử giữ package gốc `com.artisan.cafe` và `support/`.

## Thứ tự và chỗ dễ sai

1. V11 → token `typ` → `SessionContextTransactionManager` khai báo `app.customer_id` → idempotency → duyệt PIN → bàn → đơn → pha → tách, gộp.
2. Không cập nhật `status` bằng cách lưu entity cũ; đọc `FOR UPDATE` rồi đổi, để hai máy không ghi đè.
3. Khóa nhiều đơn theo thứ tự mã tăng dần để tránh khóa chéo.
4. Không phát realtime trong transaction; dùng `TransactionSynchronization.afterCommit` của giao dịch vật lý và bỏ các tin đăng ký sau savepoint bị rollback.
5. Mã duyệt: khóa hàng rồi dùng `clock_timestamp()` để kiểm tra hạn, và cập nhật `used_at` bằng `UPDATE ... RETURNING` trong cùng transaction với thao tác.
6. Giới hạn theo IP (10 lượt mỗi 10 phút, tối đa 10.000 IP) lưu trong bộ nhớ nên chỉ đúng với một instance. Mỗi lần gọi tạo đơn hoặc thêm món đều tính một lượt, kể cả khi lỗi 400/404/409, để khách không dò mã theo dõi hay mã QR; request phát lại cùng `Idempotency-Key` không tính thêm. IP lấy từ `server.forward-headers-strategy=native` và chỉ tin `X-Forwarded-For` từ proxy trong `CAFE_TRUSTED_PROXIES` (mặc định chỉ loopback); sau reverse proxy phải đặt đúng dải của proxy, không để `.*`.
   `ExpireOrdersJob` hủy đơn web và đơn QR còn `PENDING`, chưa trả, quá `order.web_expire_minutes`; đơn QR đã `CONFIRMED` không hủy. Tin `/topic/public/queue` chỉ báo "tải lại GET /api/public/queue" (không mã đơn, không thông tin khách), phát sau commit khi đơn mang đi đổi trạng thái; các tính năng hủy/hoàn tiền sau này phải gọi `AfterCommitPublisher.publishQueue`.
7. Endpoint ghi cần khóa nhận tham số MVC `IdempotencyRequest` và gọi `IdempotencyService.execute(request, authorize, operation)`. Callback `authorize` dùng cùng bước kiểm quyền ở service cho lần đầu và phát lại; kiểm lại quyền sau khi lấy khóa. Actor là nhân viên, khách đăng nhập hoặc IP của khách ẩn danh; endpoint gồm method và đường dẫn cụ thể. Nội dung so sánh gồm JSON đã chuẩn hóa và query string; body quá 2 MiB trả `413 PAYLOAD_TOO_LARGE`. Yêu cầu trùng khóa chờ tối đa 5 giây, quá hạn trả `409 IDEMPOTENCY_IN_PROGRESS` để thử lại. Kết quả đã commit được đọc không khóa hàng; cùng nội dung thì phát lại status và body, khác nội dung trả `409 IDEMPOTENCY_MISMATCH`. Chỉ lưu `ResponseEntity` trả trực tiếp với status 2xx, 400, 404, 409 hoặc 422; trả lỗi 4xx thuộc danh sách trước khi ghi nghiệp vụ. Status khác hoặc exception rollback giao dịch để lần sau có thể thực thi lại.

## Complexity Tracking

Không có vi phạm.
