# Test thanh toán MoMo (sandbox)

Hướng dẫn chạy thử thanh toán MoMo trên máy dev. Đã test thành công ngày 02/12/2026 bằng thẻ ATM test.

## 1. Cấu hình `.env` (thư mục gốc, không commit)

```env
# Bộ khóa test công khai trong mã mẫu chính thức của MoMo (github.com/momo-wallet/payment)
MOMO_PARTNER_CODE=MOMO
MOMO_ACCESS_KEY=F8BBA842ECF85
MOMO_SECRET_KEY=K951B6PE1waDMi640xX08PD3vg6EkVlz

# payWithMethod: trang MoMo cho chọn ví / thẻ ATM / thẻ quốc tế -> trả được bằng thẻ test, không cần app
# captureWallet (mặc định): chỉ có mã QR, phải quét bằng app MoMo bản test
MOMO_REQUEST_TYPE=payWithMethod
```

Các URL `MOMO_CREATE_URL`, `MOMO_QUERY_URL`, `MOMO_REFUND_URL` để mặc định (`test-payment.momo.vn`).
Sửa `.env` xong phải **khởi động lại backend**. Kiểm tra backend đã nhận khóa:

```bash
curl -s http://localhost:8080/api/public/payment-gateways   # phải có "MOMO"
```

Bộ khóa trên dùng chung, chỉ để test. Môi trường thật phải dùng khóa riêng lấy từ MoMo Business và để
`MOMO_REQUEST_TYPE=captureWallet`.

## 2. Thẻ test

### Thẻ ATM nội địa (Napas) — dùng với `payWithMethod` hoặc `payWithATM`

Tất cả dùng tên chủ thẻ `NGUYEN VAN A`, ngày phát hành `03/07`, mã OTP là chữ `OTP`.

| Số thẻ | Kết quả |
|---|---|
| `9704 0000 0000 0018` | **Thành công** (đã test 02/12/2026) |
| `9704 0000 0000 0026` | Thẻ bị khóa |
| `9704 0000 0000 0034` | Không đủ số dư |
| `9704 0000 0000 0042` | Vượt hạn mức |

### Thẻ quốc tế — dùng với `payWithMethod` hoặc `payWithCC`

CVC `111`, hạn `05/26`. Hạn này đã qua tại thời điểm viết, có thể bị từ chối; ưu tiên thẻ ATM ở trên.

| Số thẻ | OTP | Kết quả |
|---|---|---|
| `5200 0000 0000 1096` | Có | Thành công |
| `5200 0000 0000 1104` | Có | Thất bại |
| `4111 1111 1111 1111` | Không | Thành công |

### Ví MoMo (app MoMo bản test)

App MoMo test **không có trên App Store / CH Play**; MoMo cấp link trên trang dành cho nhà phát triển.
Mật khẩu và OTP của tài khoản test: `000000`. Số điện thoại test (theo bài Viblo 2020, có thể đã đổi):

| Kết quả | Số điện thoại |
|---|---|
| Thành công | `0917003003`, `0917030000`, `0917030003`, `0917030030`, `0917030300`, `0917300300` |
| Thất bại | `0916005000`, `0916005050`, `0916005500` |
| Hạn mức 20 triệu | `0919100100`, `0919100010`, `0919100001`, `0919010100`, `0919010010`, `0919100101` |
| Hạn mức 5 triệu | `0918002000`, `0918002020`, `0918002200` |

## 3. Các bước test

### Khách đặt món trên web

1. Đặt món → **Thanh toán MoMo / VNPAY** → chọn **MoMo**.
2. Trên trang MoMo chọn **thẻ ATM / Napas**, nhập `9704 0000 0000 0018`, `NGUYEN VAN A`, `03/07`, OTP `OTP`.
3. MoMo chuyển về trang kết quả của quán → phải hiện **Đã thanh toán**.
4. Đơn ở trạng thái **Mới**: vào POS → **Đơn** để nhận đơn và chuyển sang pha chế.

### Thu ngân trên POS

POS → đơn → **Thu tiền** → MoMo → tạo mã QR. Trả bằng thẻ test như trên (mở `payUrl`) hoặc dùng script ở mục 4.

### Thử các tình huống lỗi

Dùng thẻ `…0026`, `…0034`, `…0042` (ATM) hoặc `5200 0000 0000 1104` (quốc tế): trang kết quả phải báo
thất bại, đơn vẫn **chưa thanh toán** và cho thử lại.

## 4. Không có thẻ/app: giả lập MoMo báo kết quả

`localhost` không nhận được IPN từ MoMo. Thay vào đó, khi đang ở trang thanh toán MoMo, chạy:

```bash
python3 scripts/dev/momo-simulate-ipn.py A1026          # MoMo báo thành công
python3 scripts/dev/momo-simulate-ipn.py A1026 --fail   # MoMo báo thất bại
```

`A1026` là mã đơn (trên trang MoMo, "Mã đơn hàng" `MM-A1026-…` → mã đơn `A1026`). Rồi bấm **Quay về** trên trang MoMo.
Backend vẫn kiểm chữ ký, `partnerCode`, mã giao dịch và số tiền như với IPN thật; gửi lại IPN không ghi tiền lần hai.

Muốn nhận IPN thật: mở đường hầm công khai tới cổng 8080 (vd. `cloudflared tunnel --url http://localhost:8080`)
rồi đặt `MOMO_IPN_URL=<url-công-khai>/api/public/momo/ipn`.

## 5. Xử lý sự cố

| Hiện tượng | Nguyên nhân / cách xử lý |
|---|---|
| "Chưa cấu hình cổng thanh toán MoMo" | Thiếu khóa trong `.env` hoặc chưa khởi động lại backend |
| "MoMo đang xắn tay áo khắc phục…" sau khi quét QR | Quét mã sandbox bằng app MoMo **thật**. Dùng thẻ test (`payWithMethod`) hoặc script giả lập |
| MoMo báo lỗi loại giao dịch | Đặt `MOMO_REQUEST_TYPE=captureWallet` rồi dùng script giả lập |
| Trang `developers.momo.vn` báo 403 | Trang chặn một số truy cập; thông tin cần thiết đã ghi trong file này |
| Không nhận IPN | Bình thường với `localhost`. Trang return và job đối soát (mỗi phút) tự hỏi lại MoMo |

## Nguồn

- [MoMo – Test Instructions](https://developers.momo.vn/v3/docs/payment/onboarding/test-instructions/)
- [MoMo – ATM One-Time Payments](https://developers.momo.vn/v3/docs/payment/api/atm/onetime/)
- [MoMo – Collection Link (payWithMethod)](https://developers.momo.vn/v3/docs/payment/api/collection-link/)
- [Mã mẫu chính thức của MoMo](https://github.com/momo-wallet/payment)
- [Adyen – Napas test cards](https://docs.adyen.com/payment-methods/napas-card/web-component)
- [Viblo – Payment with MoMo (2020)](https://viblo.asia/p/payment-with-momo-eW65GbpOlDO)
