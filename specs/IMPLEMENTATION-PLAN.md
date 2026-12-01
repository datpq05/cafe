# Kế hoạch triển khai 003 → 014

Nguồn: `specs/ROADMAP.md` (thứ tự đợt, D01–D18, G01–G07), `specs/<feature>/{spec,plan,tasks}.md`, `AGENTS.md`,
phân công agent trong `CLAUDE.md`. Tài liệu này chỉ sắp lịch và giao việc; nội dung kỹ thuật nằm trong spec của
từng tính năng.

## 0. Hiện trạng (01/12/2026)

| Tính năng | Task xong / tổng |
|---|---|
| 001-cafe-database, 002-cafe-be | 35 / 35 ✅ |
| 003 → 014 | 0 / 175 |

### Việc phải xử lý trước khi code (blocker)

| # | Vấn đề | Đề xuất |
|---|---|---|
| B1 | Máy có `openjdk 25`, AGENTS.md yêu cầu JDK 21 | Cài JDK 21 (sdkman/apt) và đặt `JAVA_HOME` khi chạy `mvnw` |
| B2 | Không có `pwsh`, nên `database/run.ps1` không chạy được | Cài PowerShell 7 cho Linux, hoặc thêm `database/run.sh` tương đương (hỏi nhóm) |
| B3 | Lệnh trong AGENTS.md dùng đường dẫn Windows (`cafe-be\mvnw`) | Trên Linux dùng `cd cafe-be && ./mvnw ...` |
| B4 | Cần Docker cho Testcontainers | Đã có `/usr/bin/docker`; kiểm tra quyền chạy không cần sudo |
| B5 | Chưa có khóa VNPAY sandbox (ROADMAP §9) | Không chặn 004 (dùng máy chủ giả); chỉ chặn T017 của 004 |

## 1. Quy trình chung cho mỗi tính năng

1. Orchestrator tạo nhánh `<số>-<tên>` từ `dev_datpq` (hoặc nhánh nhóm chỉ định), ghi `.specify/feature.json`.
2. Chạy `/speckit-analyze`. Có mâu thuẫn spec ↔ database ↔ constitution thì **dừng và hỏi** (AGENTS.md).
3. Giao task theo bảng bên dưới. Task về tiền, kho, điểm, két, lương: **viết test trước** (giao tester hoặc chính
   engineer viết test ở bước đầu, rồi mới code).
4. Sau mỗi phase: reviewer → tester (`./mvnw test` hoặc `npm run lint && npm run build`) → đánh dấu `[X]`.
5. Cuối tính năng: `/speckit-converge`, cập nhật Swagger, `database-contract.md`, merge.

Gate "xong": mọi tình huống chấp nhận có test đạt; lint/build đạt; Swagger có API mới; màn FE đủ 4 trạng thái
(tải, trống, lỗi, thành công); `tasks.md` không còn `[ ]`.

## 2. Lịch theo đợt

Migration giữ chỗ: V11 (003), V12 (008), V13 (005), V14 (009), V15 (010, dự phòng). Trong một đợt, merge theo số
migration tăng dần.

### Đợt 1 — song song 2 luồng

**Luồng A: 003-orders (BE, V11)** — lớn nhất, là nền cho mọi BE sau.

| Bước | Task | Agent | Ghi chú |
|---|---|---|---|
| A1 | T002, T003 (sửa `run.ps1`, V11, test SQL) | db-engineer | Chờ B2. V11 gồm G02–G07 + `approval_tokens` |
| A2 | T001 Fixtures | tester | Song song A1 |
| A3 | T004 `typ` JWT (G01), T005, T006 (G05) | be-engineer | Sau A1 |
| A4 | T007 idempotency, T009 approval (D12) | be-engineer | Test trước. Sau A1 |
| A5 | T008 AfterCommitPublisher | quick-fix | [P] |
| A6 | T010–T013 US1 tạo/xác nhận/hoàn thành đơn (D01, D02, D03) | be-engineer | MVP |
| A7 | T014–T016 US2 đơn public, giới hạn IP, hết hạn (D05) | be-engineer (phiên 2) | Sau A6 |
| A8 | T017–T018 US3 kitchen + realtime (D04), test song song | be-engineer | Sau A6, song song A7 |
| A9 | T019–T021 US4 bàn, tách/gộp, hủy có duyệt (D10) | be-engineer | Sau A6 |
| A10 | Review toàn bộ diff (tiền nguyên, audit, quyền) | reviewer | Sau mỗi phase |
| A11 | T022 chạy toàn bộ test, contract, Swagger | tester + docs-writer | |

**Luồng B: 011-fe-foundation (FE)** — **TẠM DỪNG (01/12/2026): chủ dự án ưu tiên làm hết backend trước, FE để sau.**
Đã xong T001–T011 (commit trên nhánh `011-fe-foundation`, worktree `../cafe-011-fe`); T012 làm dở, chưa đánh dấu.
Đợt 4 (012, 013, 014) chỉ bắt đầu sau khi xong Đợt 3.

| Bước | Task | Agent |
|---|---|---|
| B1 | T001, T002 cài thư viện, vitest, ghi lỗi lint có sẵn | quick-fix |
| B2 | T003 money/datetime/idempotency (test trước), T004 tokens.css | fe-engineer (agy) |
| B3 | T005 http.ts + msw, T006 realtime.ts | fe-engineer (agy) |
| B4 | T007 components/ui + test bàn phím | fe-engineer (agy) |
| B5 | T008, T009 router, guard, session store | fe-engineer (agy) |
| B6 | T010, T011 thực đơn tiếng Việt, nối `/api/menu` | fe-engineer (agy) |
| B7 | T012 Dockerfile FE, compose, README | quick-fix + docs-writer |
| — | Thiết kế bố cục từ `docs/canvas/{PosBar,AdminNav,CustNav,States}` | gemini-hydrogen (plan mode) trước B4 |

### Đợt 2 — 4 tính năng BE song song (sau khi 003 merge)

Mỗi tính năng một phiên be/db-engineer riêng, chỉ sửa package mình sở hữu (ROADMAP §8).

| Tính năng | Migration | Agent chính | Điểm cần chú ý |
|---|---|---|---|
| 004-payments | — | be-engineer `#high` | Ca két, VNPAY ký/IPN (10 luồng song song), hoàn tiền, giảm giá tay. Test trước |
| 006-menu-admin | — | be-engineer phiên 2 | Ảnh (D16), công thức + giá vốn, `rule` khuyến mãi dùng chung với 005 |
| 007-inventory | — | be-engineer phiên 3 | `CashTransactionWriter` (dùng lại ở 009, 010); phiếu kho, kiểm kê |
| 008-hr | V12 | db-engineer → be-engineer phiên 4 | Chấm công D18, chặn mất quản trị cuối; nối `clockIn` của 004 |

Rủi ro xung đột: `SecurityConfig`, `AppProperties`, `docker-compose.yml`, `application.yaml` — orchestrator gộp
các thay đổi này tuần tự, không giao song song. Merge thứ tự: 004, 006, 007, rồi 008 (V12).

### Đợt 3 — BE còn lại

| Tính năng | Migration | Agent | Phụ thuộc |
|---|---|---|---|
| 005-customers-loyalty | V13 | db-engineer → be-engineer | 004, 006, 008. OTP log ở `dev` (D13), D06–D09 |
| 009-payroll | V14 | db-engineer → be-engineer `#high` | 007, 008. Bảng mẫu 8 người, test trước |
| 010-finance-reports | V15 nếu cần | be-engineer | 004, 007. Báo cáo bằng `JdbcClient` đọc view, Excel chống công thức |

Merge theo V13 → V14 → V15.

### Đợt 4 — FE theo vai trò (song song)

| Tính năng | Agent | Canvas |
|---|---|---|
| 012-fe-customer | fe-engineer (agy) phiên 1 | CustHome, Checkout, CustPay, Tracking, Loyalty, ... |
| 013-fe-pos | fe-engineer (agy) phiên 2, `xhigh` cho Pay/SplitBill | Main, Tables, Kds, Pay, CloseShift, ... |
| 014-fe-admin | fe-engineer (agy) phiên 3 → dự phòng `openai/gpt-6.2-astra` | Products, Stock, Payroll, Revenue, ... |

Mỗi tính năng FE: gemini-hydrogen phân tích canvas → fe-engineer code → tester (lint, build, vitest) →
reviewer (không tính tiền trong component, đủ 4 trạng thái) → chạy thử bằng Docker.

## 3. Ước lượng khối lượng

| Đợt | Task | Luồng song song tối đa |
|---|---|---|
| 1 | 22 + 12 = 34 | 2 (BE, FE) + quick-fix |
| 2 | 17 + 10 + 9 + 11 = 47 | 4 |
| 3 | 14 + 8 + 9 = 31 | 3 |
| 4 | 10 + 10 + 12 = 32 | 3 |

## 4. Bước tiếp theo

1. Nhóm xác nhận cách xử lý B1, B2 và nhánh gốc.
2. Bắt đầu Đợt 1: tạo nhánh `003-orders` và `011-fe-foundation`, chạy `/speckit-analyze` cho cả hai.
