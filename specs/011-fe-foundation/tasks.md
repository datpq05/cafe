# Tasks: Nền tảng FE

**Input**: `specs/011-fe-foundation/`

## Phase 1: Setup

- [X] T001 Cài thư viện đã duyệt trong plan vào `cafe-fe/package.json`; cấu hình vitest
- [X] T002 Chạy lint và build trên mã hiện tại, ghi lại lỗi có sẵn

## Phase 2: Foundational

- [X] T003 [P] Kiểm thử và `utils/money.ts`, `utils/datetime.ts`, `utils/idempotency.ts`
- [X] T004 [P] `styles/tokens.css`
- [X] T005 `services/http.ts`, xử lý lỗi và phiên, kiểm thử với msw
- [X] T006 `services/realtime.ts`

## Phase 3: User Story 3 (P1)

- [X] T007 [US3] `components/ui/` và kiểm thử bàn phím cho Modal, ConfirmDialog, PinDialog

## Phase 4: User Story 1 (P1) 🎯 MVP

- [ ] T008 [US1] Router, layout, guard, trang đăng nhập nhân viên, không có quyền, không tìm thấy; gắn route /dev/ui cho DevUiPage
- [ ] T009 [US1] `stores/session.ts` và kiểm thử guard

## Phase 5: User Story 2 (P1)

- [ ] T010 [US2] Chuyển thực đơn, chi tiết, giỏ sang cấu trúc mới, tiếng Việt, VND
- [ ] T011 [US2] Nối `/api/menu`, trạng thái, tìm kiếm

## Phase 6: Polish

- [ ] T012 Dockerfile FE, service `fe`, README; lint, build, kiểm thử
