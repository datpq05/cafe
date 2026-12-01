# Implementation Plan: Web khách

**Branch**: `012-fe-customer` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

Màn trong `pages/customer/`, dùng nền 011.

## Constitution Check

Đạt: service và hook, tổng tiền từ máy chủ, điện thoại trước, đủ trạng thái.

## Màn và API

| Route | Canvas | API |
|---|---|---|
| `/` | CustHome | `/api/menu/*`, `/api/customer/loyalty` |
| `/menu`, `/menu/:id` | màn FE sẵn có | `/api/menu/products` |
| `/t/:qrToken` | CustHome | `/api/public/tables/{qrToken}` |
| `/login` | CustLogin | `/api/customer/auth/*` |
| `/checkout` | Checkout | `/api/public/orders`, `promotion`, `points`, `voucher` |
| `/pay/:guestToken`, `/pay/return` | CustPay | `/api/public/orders/{guestToken}/vnpay` |
| `/orders/:guestToken`, `/queue` | Tracking | `/api/public/orders/{guestToken}`, `/api/public/queue` |
| `/orders` | History | `/api/customer/orders` |
| `/loyalty` | Loyalty | `/api/customer/loyalty`, `rewards`, `vouchers` |
| `/profile` | Profile | `/api/customer/me` |
| `/favorites` | Favorites | `/api/customer/favorites` |
| `/notifications` | Notices | `/api/customer/notifications` |

## Chỗ dễ sai

- Thứ tự thanh toán: tạo đơn → áp ưu đãi → đổi điểm → tạo giao dịch. Không tạo đơn lại khi quay lui; giữ `guestToken`.
- Canvas có lựa chọn thẻ và ví riêng: gộp thành VNPAY vì thẻ và ngân hàng chọn ở trang VNPAY.
- Canvas có nút "Tôi đã chuyển khoản": thay bằng trạng thái chờ máy chủ.
- Không có kênh realtime cho khách vãng lai: hỏi lại mỗi 5 giây khi trang đang hiện; khách đăng nhập dùng `/user/queue/orders`.

## Complexity Tracking

Không có vi phạm.
