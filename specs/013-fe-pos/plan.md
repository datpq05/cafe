# Implementation Plan: POS, pha chế và gọi số

**Branch**: `013-fe-pos` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

Màn trong `pages/pos/`, `/queue-board`, `/me`.

## Constitution Check

Đạt: trạng thái từ máy chủ, quyền chỉ để ẩn hiện, đủ trạng thái, không chỉ dùng màu.

## Màn và API

| Route | Canvas | API |
|---|---|---|
| `/pos/login`, `/pos/open-shift` | OpenShift | `/api/auth/login`, `/api/pos/cash-shifts` |
| `/pos` | Main | `/api/menu`, `/api/pos/orders`, `promotion`, `customer` |
| `/pos/pay/:id` | Pay | `/api/pos/orders/{id}/payments`, `vnpay`, `discounts` |
| `/pos/tables` | Tables | `/api/pos/tables`, `reservations`, `move`, `clean` |
| `/pos/orders` | Orders | `/api/pos/orders` |
| `/pos/kitchen` | Kds | `/api/pos/kitchen` |
| `/pos/split/:id` | SplitBill | `split`, `merge`, `payments` |
| `/pos/invoices` | Invoice | `/api/pos/invoices`, `refunds` |
| `/pos/close-shift` | CloseShift | `/api/pos/cash-shifts/{id}/close` |
| `/queue-board` | QueueBoard | `/api/public/queue` |
| `/me` | MyShift | `/api/me/*` |

## Chỗ dễ sai

- Canvas Main tạo đơn ở máy khách; thật ra đơn chỉ lên máy chủ khi bấm gửi hoặc thanh toán, dùng một `Idempotency-Key` cho tới
  khi thành công.
- Canvas Orders cho bấm tuần tự mọi trạng thái: chỉ hiện nút người dùng có quyền và hợp lệ theo D01, D02.
- Đăng nhập POS dùng tên và mật khẩu; PIN chỉ để duyệt. Ô PIN trên canvas OpenShift thay bằng mật khẩu.
- Nhận realtime thì làm mới truy vấn theo mã, không tự sửa dữ liệu trong bộ nhớ đệm.
- `PinDialog` không lưu PIN, xóa ô sau mỗi lần gửi.

## Complexity Tracking

Không có vi phạm.
