# Hướng dẫn cho AI viết code

Dự án Artisan Cafe là bài tập lớn của nhóm: quản lý bán hàng cafe tại chỗ và mang đi.

## Đọc theo thứ tự
1. `.specify/memory/constitution.md`: quy tắc bắt buộc.
2. `specs/ROADMAP.md`: nghiệp vụ, quyết định, quy ước API, thứ tự làm.
3. `specs/<số>-<tên>/spec.md`, `plan.md`, `tasks.md` của tính năng được giao.
4. `database/migrations/`: nguồn sự thật về dữ liệu. `specs/001-cafe-database/contracts/database-contract.md`.
5. `docs/canvas/<Màn>.dc.html`: giao diện mẫu, chỉ lấy bố cục và nội dung, số liệu là hư cấu.

## Cách làm một tính năng
- Backend tổ chức package theo tầng dưới `com.artisan.cafe`, theo ROADMAP §4 (D19).
  Service tách interface trong `service/` và implementation trong `service/impl/`; controller không chia thư mục theo tiền tố URL.
- Làm đúng một tính năng mỗi lần, theo thứ tự trong ROADMAP, trên nhánh cùng tên thư mục spec.
- Đặt `.specify/feature.json` trỏ tới thư mục tính năng rồi chạy `/speckit-analyze`, `/speckit-implement`, `/speckit-converge`.
- Viết kiểm thử trước cho tiền, kho, điểm, két, lương. Đánh dấu `[X]` trong `tasks.md` khi xong việc và kiểm thử đạt.
- Spec mâu thuẫn với database hoặc constitution: dừng và hỏi, không tự chọn.

## Không được
- Sửa migration đã có (V1 đến V10). Chỉ thêm V mới và cấp quyền cho `cafe_app` trong chính file đó.
- Dùng `record` cho DTO; trả entity ra API; cho controller gọi repository; tính tiền bằng `double` hoặc `float`.
- Ghi các cột do database tính: tổng đơn, `payment_status`, điểm, tồn kho, `expected_cash`, `net_pay`.
- Ghi dữ liệu ngoài `@Transactional`; tắt trigger; nối ứng dụng bằng tài khoản sở hữu lược đồ.
- Thêm thư viện ngoài danh sách đã duyệt mà không hỏi.
- Đưa mật khẩu, khóa VNPAY hoặc file `.env` vào commit.

## Lệnh
| Việc | Lệnh |
|---|---|
| Biên dịch BE | `cafe-be\mvnw -q test-compile` với `JAVA_HOME` là JDK 21 |
| Kiểm thử BE | `cafe-be\mvnw test`, cần Docker |
| Kiểm thử database | `database\run.ps1 test` |
| Chạy tất cả | `docker compose --env-file database/.env up -d --build --wait` |
| FE | trong `cafe-fe`: `npm ci`, `npm run lint`, `npm run build` |

## Xong nghĩa là
Mọi tình huống chấp nhận trong spec có kiểm thử đạt; lint và build đạt; Swagger có API mới; màn FE có đủ bốn
trạng thái tải, trống, lỗi, thành công; không còn việc nào chưa đánh dấu trong `tasks.md`.
