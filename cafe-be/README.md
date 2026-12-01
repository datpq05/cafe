# cafe-be

Spring Boot 4.1.3, Java 21, PostgreSQL 16. DTO là class, ánh xạ bằng MapStruct.

## Chạy bằng Docker (từ thư mục gốc repo)

```powershell
Copy-Item database/.env.example database/.env
```

```powershell
docker compose --env-file database/.env up -d --build --wait
```

- API: http://localhost:8080/api/menu/products
- Swagger: http://localhost:8080/swagger

Nạp dữ liệu mẫu, chạy một lần:

```powershell
docker exec cafe-db psql -v ON_ERROR_STOP=1 -q --single-transaction -U cafe -d cafe_be -f /work/seed/seed.sql
```

Sau đó khởi động lại backend để đặt mật khẩu thử cho nhân viên mẫu (`nv01` đến `nv10`, mật khẩu là
`CAFE_DEV_PASSWORD`):

```powershell
docker restart cafe-be
```

Dừng, giữ dữ liệu:

```powershell
docker compose --env-file database/.env stop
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
