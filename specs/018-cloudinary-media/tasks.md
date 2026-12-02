# Tasks 018 — Cloudinary

- [ ] M1 (BE) Lớp lưu trữ `MediaStorage` (Local + Cloudinary, chọn theo `CLOUDINARY_URL`), mở rộng `POST /api/admin/media`
  theo hợp đồng trong spec, giới hạn 5 MB cấu hình được, mã lỗi; danh mục trả `active`, `displayOrder`; test (Cloudinary
  được mock), OpenAPI; `.env.example`.
- [ ] M2 (FE) Component tải ảnh dùng chung + hàm URL Cloudinary dùng chung; form món; sửa danh mục có ảnh; hiển thị ảnh ở
  quản trị, thực đơn/trang chủ/chi tiết món của khách; test.
- [ ] M3 Kiểm tra tay với tài khoản Cloudinary thật khi có `CLOUDINARY_URL`.

Kiểm tra: `cd cafe-be && ./mvnw test`; `cd cafe-fe && npm run lint && npm run build && npm test`.
