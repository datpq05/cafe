# Ảnh mẫu thực đơn

Ảnh mẫu cho 22 món và 8 danh mục trong `database/seed/seed.sql`. Nguồn: [Pexels](https://www.pexels.com), theo
[giấy phép Pexels](https://www.pexels.com/license/) (dùng miễn phí, kể cả thương mại, không bắt buộc ghi nguồn; không bán
lại ảnh nguyên bản). Ảnh được chọn và xem lại bằng mắt ngày 02/12/2026; loại các ảnh có logo thương hiệu khác hoặc cờ.

Ảnh lưu trên Cloudinary tại `artisan-cafe/products/<sku>`. Tải lại / cập nhật database dev:

```bash
python3 scripts/dev/seed-menu-images.py            # tải lên Cloudinary, in URL
python3 scripts/dev/seed-menu-images.py --apply    # và gán cho món/danh mục chưa có ảnh Cloudinary
```

Đây là ảnh minh họa cho môi trường dev/demo. Khi vận hành thật, quản lý nên thay bằng ảnh chụp món của quán
(Thực đơn → Món → ảnh).

| SKU | Món | Ảnh Pexels |
|---|---|---|
| CF01 | Cà phê sữa đá | [9035556](https://www.pexels.com/photo/9035556/) |
| CF02 | Bạc xỉu | [10738363](https://www.pexels.com/photo/10738363/) |
| CF03 | Artisan Latte | [11137171](https://www.pexels.com/photo/11137171/) |
| CF04 | Caramel Macchiato | [17541113](https://www.pexels.com/photo/17541113/) |
| CF05 | Espresso Tonic | [26626461](https://www.pexels.com/photo/26626461/) |
| TR01 | Trà đào cam sả | [17525264](https://www.pexels.com/photo/17525264/) |
| TR02 | Trà vải | [16820484](https://www.pexels.com/photo/16820484/) |
| TR03 | Matcha latte đá | [32599371](https://www.pexels.com/photo/32599371/) |
| TS01 | Trà sữa oolong | [13377433](https://www.pexels.com/photo/13377433/) |
| TS02 | Trà sữa đường đen | [6412832](https://www.pexels.com/photo/6412832/) |
| TS03 | Trà sữa lài | [6412836](https://www.pexels.com/photo/6412836/) |
| DX01 | Cookie đá xay | [3727250](https://www.pexels.com/photo/3727250/) |
| DX02 | Matcha đá xay | [3186751](https://www.pexels.com/photo/3186751/) |
| NE01 | Nước cam | [5511227](https://www.pexels.com/photo/5511227/) |
| NE02 | Nước dưa hấu | [11009208](https://www.pexels.com/photo/11009208/) |
| BA01 | Bánh su matcha | [16402082](https://www.pexels.com/photo/16402082/) |
| BA02 | Croissant hạnh nhân | [30427445](https://www.pexels.com/photo/30427445/) |
| BA03 | Tiramisu | [20586637](https://www.pexels.com/photo/20586637/) |
| BM01 | Bánh mì phô mai | [5419207](https://www.pexels.com/photo/5419207/) |
| BM02 | Sandwich gà | [1600714](https://www.pexels.com/photo/1600714/) |
| SC01 | Sữa chua đá | [12042271](https://www.pexels.com/photo/12042271/) |
| SC02 | Sữa chua trái cây | [7937483](https://www.pexels.com/photo/7937483/) |

Ảnh danh mục dùng lại ảnh một món tiêu biểu: Cà phê ← CF03, Trà ← TR01, Trà sữa ← TS01, Đá xay ← DX02,
Nước ép ← NE01, Bánh ngọt ← BA03, Bánh mặn ← BM01, Sữa chua ← SC02.

Ghi chú độ khớp: Espresso Tonic dùng ảnh espresso trong ly (không tìm được ảnh espresso tonic phù hợp); Bánh su matcha
dùng ảnh bánh choux kem (không có ảnh choux matcha phù hợp); Sữa chua đá dùng ảnh sữa chua trái cây.

## Ảnh thương hiệu

| Dùng ở | Ảnh Pexels | Cloudinary |
|---|---|---|
| Khối trái trang đăng nhập nhân viên (`cafe-fe/src/app/brand.ts`) | [34094296](https://www.pexels.com/photo/34094296/) — quầy pha chế ánh đèn ấm, không logo | `artisan-cafe/brand/login-cover` |
