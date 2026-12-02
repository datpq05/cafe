# Spec 018 — Ảnh món, đồ uống và danh mục trên Cloudinary

Ngày: 02/12/2026 · Trạng thái: đã duyệt (chủ dự án yêu cầu) · Nguồn: canvas `ProductForm.dc.html`, `Products.dc.html`,
`Options.dc.html`, `CustHome.dc.html`.

## Bối cảnh

DB đã có `categories.image_url` và `products.image_url`. Backend có `POST /api/admin/media` nhưng lưu file vào ổ đĩa
(`CAFE_MEDIA_DIR`) và phát lại qua `GET /api/media/{file}` — không dùng được khi chạy nhiều máy, không có CDN, không resize.

## Mục tiêu

1. Quản lý tải ảnh cho **món ăn và đồ uống** (products) và **danh mục thực đơn** (categories); ảnh lưu trên Cloudinary.
2. Khách và POS thấy ảnh đã tối ưu (định dạng, chất lượng, kích thước theo chỗ hiển thị) qua CDN Cloudinary.
3. Không có khóa Cloudinary (dev, test, CI) thì tự dùng lưu trữ ổ đĩa như hiện nay.

## Quyết định

- **Upload qua backend** (không ký cho trình duyệt tải thẳng): khóa chỉ ở server, giữ kiểm tra file bằng magic bytes.
- **Cấu hình**: `CLOUDINARY_URL=cloudinary://<api_key>:<api_secret>@<cloud_name>` trong `.env`; `CLOUDINARY_FOLDER`
  (mặc định `artisan-cafe`). Có `CLOUDINARY_URL` → Cloudinary, không có → ổ đĩa.
- **Không migration**: lưu URL HTTPS của Cloudinary vào `image_url` sẵn có.
- **Không xóa ảnh cũ** trên Cloudinary khi thay ảnh (theo tinh thần không xóa vật lý; dọn dẹp để sau).
- Thư viện mới: `com.cloudinary:cloudinary-http5` (SDK chính thức) — lý do: ký request, upload multipart, retry; tự viết
  lại dễ sai chữ ký.

## Hợp đồng API

`POST /api/admin/media?kind=PRODUCT|CATEGORY` (multipart `file`, quyền `PRODUCT_MANAGE`; `kind` mặc định `PRODUCT`)
→ `201`:

```json
{ "url": "https://res.cloudinary.com/<cloud>/image/upload/v1733/artisan-cafe/products/abc.webp",
  "filename": "abc.webp", "contentType": "image/webp", "size": 183204,
  "provider": "CLOUDINARY", "publicId": "artisan-cafe/products/abc", "width": 1200, "height": 900 }
```

- Giữ nguyên các trường cũ (`url`, `filename`, `contentType`, `size`); thêm `provider` (`CLOUDINARY` | `LOCAL`),
  `publicId`, `width`, `height` (null khi `LOCAL`).
- Chỉ nhận PNG, JPEG, WebP (kiểm tra magic bytes, không tin `Content-Type`); tối đa **5 MB** (`CAFE_MEDIA_MAX_BYTES`).
- Lỗi: `400 MEDIA_INVALID` (sai định dạng/rỗng), `413` hoặc `400 MEDIA_TOO_LARGE`, `502 MEDIA_UPLOAD_FAILED` (Cloudinary lỗi,
  không lộ khóa trong thông báo/log).
- `GET /api/admin/categories` và `GET /api/menu/...` trả thêm `active`, `displayOrder` cho danh mục (để FE sửa danh mục
  không ghi đè sai — lỗi đã ghi ở 017-F4).

## Giao diện

- **Form món** (ProductForm): ô ảnh có xem trước, chọn/kéo thả, kiểm tra định dạng và dung lượng trước khi gửi, trạng thái
  đang tải, lỗi, nút thay/bỏ ảnh.
- **Danh mục và topping** (Options): sửa danh mục (tên, mô tả, ảnh, hiển thị) — dùng `PUT /api/admin/categories/{id}`.
- **Hiển thị**: danh sách món quản trị (ảnh nhỏ), thực đơn khách, trang chủ khách, chi tiết món, (tùy canvas) lưới POS.
  URL Cloudinary được thêm biến đổi `f_auto,q_auto,c_fill,w_<w>,h_<h>` theo chỗ hiển thị bằng **một hàm dùng chung**;
  URL không phải Cloudinary giữ nguyên. Thiếu ảnh → ô giữ chỗ theo token, không vỡ bố cục.

## Tình huống chấp nhận

1. Quản lý tải ảnh PNG 1 MB cho món → ảnh hiện trong form, lưu món → khách thấy ảnh ở thực đơn (URL Cloudinary có `f_auto`).
2. Tải file `.exe` đổi tên `.jpg` → bị từ chối `MEDIA_INVALID`, không có gì lên Cloudinary.
3. Tải ảnh 6 MB → bị từ chối trước khi gửi (FE) và ở server.
4. Không có `CLOUDINARY_URL` → upload vẫn chạy, `provider = LOCAL`.
5. Cloudinary lỗi mạng → `502 MEDIA_UPLOAD_FAILED`, ảnh cũ của món giữ nguyên.
6. Nhân viên không có `PRODUCT_MANAGE` → `403`.
7. Sửa danh mục (tên + ảnh) không làm đổi thứ tự hay trạng thái hiển thị.
