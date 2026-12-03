# cafe-be

Spring Boot 4.1.3, Java 21, PostgreSQL 16. DTO là class, ánh xạ bằng MapStruct.

## Chạy bằng Docker (từ thư mục gốc repo)

```powershell
Copy-Item .env.example .env
```

```powershell
docker compose up -d --build --wait
```

- API: http://localhost:8080/api/menu/products
- Swagger: http://localhost:8080/swagger

Chỉ có **một database**: `cafe_be` (`CAFE_DB_NAME`) trong container `cafe-db`, cổng `5433`. `docker compose up`
tự chạy migration (Flyway, `db-migrate`) và nạp dữ liệu mẫu một lần (`db-seed`, bỏ qua nếu đã có dữ liệu).

- Chủ sở hữu lược đồ: `CAFE_DB_USER`/`CAFE_DB_PASSWORD` (mặc định `cafe`/`cafe`) — dùng cho Flyway và DBeaver.
- Tài khoản ứng dụng: `CAFE_APP_DB_USER`/`CAFE_APP_DB_PASSWORD` (`cafe_be_app`) — backend dùng khi chạy, quyền hạn chế.

Dữ liệu mẫu cho môi trường phát triển có năm tài khoản; mật khẩu ban đầu trùng tên đăng nhập:

| Vai trò | Tên đăng nhập | Mật khẩu |
|---|---|---|
| Chủ quán | `admin` | `admin` |
| Quản lý | `manager` | `manager` |
| Thu ngân | `cashier` | `cashier` |
| Pha chế | `barista` | `barista` |
| Phục vụ | `server` | `server` |

Không dùng các tài khoản và mật khẩu mẫu này trong production. Seed chỉ chạy khi database trống;
thay đổi seed không tự cập nhật tài khoản trong database đã có dữ liệu. PIN không được đặt sẵn.
Ở profile `dev`, `CAFE_DEV_PASSWORD` vẫn chỉ dùng để khởi tạo nhân viên khác chưa có mật khẩu.

Dừng, giữ dữ liệu:

```powershell
docker compose stop
```

## Kiểm thử

Cần Docker đang chạy và `JAVA_HOME` trỏ tới JDK 21:

```powershell
.\mvnw test
```

## Quy ước

- Package theo nghiệp vụ (`auth`, `menu`, ...); controller chỉ gọi service, trả DTO.
- DTO là class với Lombok, không dùng `record`; mapper có trường thiếu sẽ lỗi biên dịch.
- Thao tác ghi phải nằm trong `@Transactional` để database biết người thao tác.
- Quyền kiểm tra bằng `@PreAuthorize("hasAuthority('...')")`, mã quyền trong bảng `permissions`.
- Lược đồ chỉ đổi bằng migration mới trong `database/migrations`.
