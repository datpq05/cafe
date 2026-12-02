# Implementation Plan: Nền tảng FE

**Branch**: `011-fe-foundation` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

## Summary

Chuyển `cafe-fe` sang cấu trúc theo tính năng và nối API.

## Technical Context

React 19, TypeScript, Vite, Tailwind 4. Thêm theo tài liệu dự án: `react-router`, `@tanstack/react-query`, `zustand`,
`react-hook-form`, `zod`, `@hookform/resolvers`, `axios`, `@stomp/stompjs`. Kiểm thử: `vitest`, `@testing-library/react`,
`@testing-library/user-event`, `jsdom`, `msw`. Vẽ QR: `qrcode.react`. Chủ dự án đã duyệt danh sách này ngày 2026-12-01.

## Constitution Check

Đạt: service và hook tách khỏi component, định dạng dùng chung, đủ trạng thái, token màu chung, kiểm thử logic tiền.

## Cấu trúc

```text
cafe-fe/src/
├── app/        router.tsx, providers.tsx, guards.tsx
├── layouts/    CustomerLayout, PosLayout (PosBar), AdminLayout (AdminNav)
├── pages/      customer/, pos/, admin/
├── features/   menu/, orders/, payments/, customers/, inventory/, hr/, payroll/, finance/
├── components/ui/  Button, Input, Select, Checkbox, Switch, Badge, Card, Modal, Drawer, Toast, Tabs,
│                   Table, Pagination, Avatar, Skeleton, EmptyState, ErrorState, ConfirmDialog, MoneyInput, PinDialog
├── services/   http.ts, realtime.ts, *.service.ts và *.mock.ts cùng interface
├── stores/     session.ts, cart.ts, pos.ts
├── hooks/  types/  utils/ (money.ts, datetime.ts, idempotency.ts)
└── styles/tokens.css
```

## Quy ước

- Token màu lấy từ `cafe-fe/src/index.css` và `docs/canvas/ui.css`; nền `#FAF5EE`, chữ `#241C15`, nhấn chữ `#A9540F`
  (đủ tương phản; `#C2671A` chỉ dùng cho mảng lớn, không dùng cho chữ nhỏ).
- Phông: Plus Jakarta Sans, tiêu đề Lora, có bộ chữ tiếng Việt.
- Lỗi API: hiện `message`; theo `code` khi cần hành động (`PRICE_CHANGED`, `STALE_DATA`, `APPROVAL_INVALID`).
- Kiểu dữ liệu viết tay trong `types/` đối chiếu Swagger; không dùng `any`.
- Route theo mục 38 tài liệu dự án, thêm `/admin/payroll`, `/admin/attendance`, `/admin/suppliers`, `/admin/cashbook`,
  `/admin/cash-shifts`, `/admin/einvoices`, `/me`, `/queue-board`, `/t/:qrToken`.
- `VITE_API_URL`, `VITE_USE_MOCK`. Chỉ ở môi trường phát triển với `VITE_USE_MOCK=true`, đăng nhập bằng `demo.pos` và mật khẩu mẫu bất kỳ không trống. `demo.locked` trả 423; tên không tồn tại trả 401. Mặc định dùng API thật.
- US1.3: khi API trả 401 cho token nhân viên hiện hành, xóa phiên và chuyển về `/pos/login` ở mọi trang. `returnTo` giữ đường dẫn nội bộ đang mở, gồm truy vấn và fragment; giỏ hàng được giữ nguyên.
- Dockerfile nginx cho FE, proxy `/api` và `/ws` tới `be`; thêm service `fe` vào `docker-compose.yml`.

## Chỗ dễ sai

- Giữ màn menu, chi tiết món, giỏ và lọc đang có; chuyển chỗ và nối API, không viết lại giao diện.
- `ProductDetailModal` hiện gọi hook sau `return` có điều kiện: phải sửa.
- Nút thêm món đang dùng `<div onClick>`: đổi sang `button`.
- Bỏ `alert()` trong `CartDrawer`.
- Giỏ lưu mã size và tùy chọn, không lưu giá để tính tiền cuối; tổng cuối lấy từ máy chủ.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| `qrcode.react` | QR thanh toán và QR bàn | Dịch vụ ảnh QR ngoài sẽ gửi URL thanh toán cho bên thứ ba |
