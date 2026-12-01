# Báo cáo tiến độ — 01/12/2026

## 1. Tổng quan

| Tính năng | Nhánh | Trạng thái |
|---|---|---|
| 001-cafe-database, 002-cafe-be | `dev_datpq` | Xong từ trước |
| 003-orders | `003-orders` | **Xong 22/22 task**, 11 commit từ `dev_datpq`, chưa push |
| 011-fe-foundation | `011-fe-foundation` (worktree `../cafe-011-fe`) | T001–T011 xong và commit; **T012 tạm dừng** (Dockerfile, nginx, service `fe`, README đang dở, chưa commit) |
| 004–010, 012–014 | — | Chưa làm |

Chủ dự án quyết định: **làm hết backend trước, FE để sau**.

## 2. Kiểm thử cuối của 003

| Loại | Kết quả |
|---|---|
| Database (`tests/01`–`08`, kiểm thử đồng thời) | Đạt |
| Backend (`./mvnw clean test`, Java 25 + Docker) | **142/142 đạt** |
| Swagger | Đủ 25 API mới của 003, có `OpenApiTests` bảo vệ |

Môi trường: máy dùng OpenJDK 25 (không cần cài JDK 21). Không có `pwsh` nên kiểm thử database chạy bằng `/tmp/opencode/dbtest.sh`
(bash tương đương `database/run.ps1 test`, không nằm trong repo).

## 3. Nội dung 003-orders

| Phần | Task | Nội dung |
|---|---|---|
| Nền và bảo mật | T001–T009 | Migration V11; JWT có `typ` STAFF/CUSTOMER (G01); `app.customer_id` (G02); khóa đăng nhập sau 5 lần sai, bộ đếm lưu DB, không lộ tên đăng nhập tồn tại (G05); `Idempotency-Key` (G06) — chỉ lưu 2xx/400/404/409/422, chờ khóa tối đa 5 giây, kiểm quyền trước khi phát lại, giới hạn body 2 MiB; realtime phát sau commit; duyệt PIN mã dùng một lần 2 phút (D12) |
| Đơn tại quầy | T010–T013 | Tạo, thêm/sửa/xóa món, xác nhận, hoàn thành; giá lấy từ DB; D01, D02, D03; quyền chặn theo URL trước khi kiểm dữ liệu |
| Đơn web/QR | T014–T016 | Khách đặt và gọi thêm qua mã theo dõi; từ chối món thiếu nguyên liệu (D05); `PRICE_CHANGED`; giới hạn 10 đơn/10 phút/IP, chỉ tin proxy nội bộ (`CAFE_TRUSTED_PROXIES`); tự hủy đơn WEB và đơn QR còn PENDING quá hạn; màn gọi số `GET /api/public/queue`, `/topic/public/queue` |
| Pha chế | T017–T018 | Bắt đầu pha, báo xong, bắt đầu riêng món gọi thêm, hàng chờ theo quầy; hai máy thao tác cùng lúc vẫn trừ kho một lần |
| Bàn và đơn | T019–T021 | Bàn, đặt bàn, dọn bàn, chuyển bàn, tách (`itemIds[]`, `parts[]`), gộp (D10), hủy món/đơn có duyệt PIN (G03); nhật ký hủy ghi người làm, người duyệt, trước/sau |
| Hoàn tất | T022 | Chạy toàn bộ kiểm thử, cập nhật `database-contract.md` cho V11, kiểm Swagger |

## 4. Quyết định

### Chủ dự án đã duyệt

| Mã | Quyết định |
|---|---|
| D19 | Backend chia package theo tầng (`configuration/`, `controller/`, `dto/request|response`, `exception/`, `mapper/`, `model/`, `repository/`, `service/` + `service/impl/`, `utils/`, `common/enums/`); service tách interface và impl |
| D03 (bổ sung) | Đơn mang đi đã trả hoặc READY không gọi thêm được (409 `ORDER_LOCKED`), nhân viên tạo đơn mới tại quầy |
| — | Tự hủy đơn QR tại bàn còn PENDING quá `order.web_expire_minutes`; đơn QR đã CONFIRMED không hủy |
| — | Chặn chuyển đơn vào bàn có khách SEATED hoặc lịch BOOKED bắt đầu trong 60 phút tới |
| — | Bàn cũ chuyển sang chờ dọn sau khi chuyển đơn đi |
| — | `/split` nhận `parts[{itemId, quantity}]` cùng `itemIds[]` là hợp đồng chính thức |
| — | Tạm dùng Copilot Sonnet cho sub agent khi OpenAI hết hạn mức |
| — | Làm hết backend trước, FE để sau |

### Agent tự chọn, cần chủ dự án xác nhận

- Lịch đặt bàn đã quá giờ kết thúc thì không còn chặn bàn.
- Bàn cũ chỉ chuyển sang chờ dọn khi không còn đơn nào khác đang mở.
- Rate limit đếm cả request lỗi (chống dò) và chỉ đúng khi chạy một máy chủ.

## 5. Còn thiếu kiểm thử

- Đơn web đang có giao dịch thanh toán chờ thì không được tự hủy — phụ thuộc 004, làm ở đó.
- Bàn bị xóa khỏi sơ đồ khi vẫn còn đơn.
- SC-001 (số lần gọi máy chủ) và SC-002 (thông báo tới màn pha chế trong 2 giây) chưa có kiểm thử tự động.
- FE 011: chưa có kiểm thử lỗi tải danh mục.

## 6. Lịch sử commit nhánh `003-orders`

```
4648643 chore(003): full test run, V11 database contract, OpenAPI path test (T022)
bddc86d feat(003): tables, reservations, move/split/merge, approved cancellation (T019-T021)
1796776 feat(003): QR add-items (D03), trusted proxies, QR PENDING expiry, public queue (T014-T016)
0f1845c Merge branch '003-orders-kitchen' into 003-orders
24661f9 feat(003): public web/QR orders, IP rate limit, expire job (T014-T016, WIP)
ed19a1b feat(003): kitchen start/ready, late item start, station queue, realtime (T017-T018)
1de22e6 feat(003): POS orders create/confirm/complete, D01-D03, URL permission rules (T010-T013)
72e318e feat(003): idempotency keys, after-commit realtime publisher, PIN approval tokens (T007-T009)
250c5bb refactor(be): layered package structure per D19 (no behavior change)
dfee405 feat(003): staff JWT typ, customer session context, login lockout (T004-T006)
69fea51 feat(003): V11 orders foundation, SQL tests, test fixtures (T001-T003)
```

Nhánh `011-fe-foundation`: `1a28ff3` (T001–T006), `5a31d47` (T007), `7410967` (T008–T009), `a83986b` (T010–T011).

## 7. Lưu ý khi gộp

- `docker-compose.yml` bị sửa ở cả hai nhánh: `003-orders` thêm `CAFE_TRUSTED_PROXIES` cho `be`, `011-fe-foundation` thêm service `fe` → sẽ xung đột.
- Khi chạy sau nginx, phải đặt `CAFE_TRUSTED_PROXIES` đúng dải mạng proxy, nếu không cả quán chung một hạn mức đặt đơn.
- File chưa commit: `CLAUDE.md`, `specs/IMPLEMENTATION-PLAN.md`, `specs/PROGRESS.md`, `.idea/`, `.openidea/`.

## 8. Quota model

| Nguồn | Trạng thái |
|---|---|
| `agy` (Gemini Hydrogen) | Hết quota, reset khoảng 08/12/2026 |
| OpenAI | Hết hạn mức |
| Copilot Sonnet | Đang dùng tạm cho be/fe-engineer và reviewer |
| opencode | Chỉ dùng model `*-free` |

## 9. Bước tiếp theo

1. Gộp `003-orders` vào `dev_datpq`.
2. Đợt 2, chạy song song: 004 thanh toán, 006 quản lý thực đơn, 007 kho, 008 nhân sự (migration V12).
3. Đợt 3: 005 khách hàng và điểm (V13), 009 lương (V14), 010 báo cáo tài chính (V15 dự phòng).
4. Sau khi xong backend: hoàn tất 011 T012, rồi 012, 013, 014.
