# Quickstart

Cần Docker Desktop đang chạy. Từ thư mục `database/`:

| Việc | Lệnh | Kết quả mong đợi |
|---|---|---|
| Dựng trống | `.\run.ps1 up` | PostgreSQL 16 tại `127.0.0.1:5433`, database `cafe` |
| Nạp dữ liệu mẫu | `.\run.ps1 seed` | 22 món, 10 khách, 10 nhân viên, 20 đơn. Chỉ chạy một lần |
| Kiểm thử | `.\run.ps1 test` | Dòng cuối "Tất cả kiểm thử đạt.", dùng database riêng `cafe_test` |
| Mở psql | `.\run.ps1 psql` | Dấu nhắc `cafe=#` |
| Dừng | `.\run.ps1 down` | Dữ liệu vẫn giữ trong volume |

Cấu hình cổng và mật khẩu phát triển trong `database/.env` (tự tạo từ `.env.example`, không commit).
