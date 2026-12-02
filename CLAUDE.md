# CLAUDE.md — Điều phối Agent cho dự án Artisan Cafe

Dự án gồm:

- `cafe-be/` — Spring Boot (Maven) backend
- `cafe-fe/` — React + TypeScript + Vite frontend
- `database/` — schema, migration, seed
- `specs/` — đặc tả theo Spec Kit (`001-cafe-database`, `002-cafe-be`, ...)
- `.specify/memory/constitution.md` — nguyên tắc bắt buộc, mọi agent PHẢI tuân thủ

---

## 1. Orchestrator

| Vai trò | Model |
|---|---|
| **Orchestrator** | `github-copilot/claude-opus-5.5` |

Orchestrator **không trực tiếp viết code triển khai** trừ thay đổi rất nhỏ (≤ 1 file, ≤ 20 dòng). Nhiệm vụ:

1. Đọc yêu cầu, `constitution.md`, `spec.md` / `plan.md` / `tasks.md` của feature liên quan.
2. Chia việc thành task độc lập, có phạm vi file rõ ràng, không chồng lấn giữa các sub agent.
3. Giao task cho sub agent phù hợp (bảng mục 2), chạy song song khi không phụ thuộc nhau.
4. Mỗi prompt giao task PHẢI gồm: mục tiêu, file/thư mục được phép sửa, tiêu chí hoàn thành, lệnh kiểm tra, các nguyên tắc constitution liên quan.
5. Nhận kết quả, giao **Reviewer** kiểm tra, rồi giao **Tester** chạy build/test.
6. Nếu lỗi: gửi lại đúng sub agent cũ (dùng lại `sessionID`) kèm log lỗi; tối đa 2 vòng, sau đó Orchestrator tự xử lý hoặc hỏi người dùng.
7. Đánh dấu `[X]` trong `tasks.md` khi task đã qua review + test, rồi tổng hợp báo cáo cho người dùng.

---

## 2. Sub agent

### 2.0. Chính sách provider

| Provider | Dùng cho | Lý do |
|---|---|---|
| `github-copilot` | **Chỉ Orchestrator** (`claude-opus-5.5`). Sub agent chỉ dùng khi cả OpenAI lẫn opencode free đều lỗi. | Quota ít, để dành cho điều phối. |
| `openai` | **Provider chính của mọi sub agent triển khai.** | Đủ dải model từ nhẹ đến mạnh. |
| `agy` (Antigravity CLI) | **Model chính của fe-engineer** và gemini-hydrogen (`gemini-4-hydrogen-low/medium/high/xhigh`). | Gemini mạnh về UI/React; quota riêng, không tốn OpenAI/Copilot. |
| `opencode` | **Chỉ model `*-free`** (giá 0/0): explorer, việc nhẹ, dự phòng. | Model trả phí cần credit; KHÔNG dùng. |

**Bậc model OpenAI** (chọn theo độ khó, ưu tiên bản nhẹ nhất đủ dùng):

| Bậc | Model | Dùng khi |
|---|---|---|
| Mạnh nhất | `gpt-6.2-sol`, `gpt-6.2-astra` | Logic nghiệp vụ phức tạp (tiền, kho, lương), kiến trúc, review sâu. |
| Cân bằng | `gpt-6.1-sol`, `gpt-6.1-terra`, `gpt-6-sol`, `gpt-6-astra` | Code CRUD, migration, UI component, viết test. |
| Nhanh / rẻ | Biến thể `-fast`, `-ultrafast`; `gpt-6-luna(-fast)`, `gpt-5.6-*` | Sửa nhỏ, chạy lệnh test, docs, đổi tên, format. |

Có thể chỉnh độ suy luận qua variant: `openai/<model>#low|medium|high|xhigh|max` (một số có `none`). Mặc định `medium`; dùng `high`/`xhigh` cho task tiền/kho/lương, `low` cho việc lặt vặt.

**Model opencode free được phép:** `deepseek-v4.1-flash-free` (đã test OK), `big-pickle`, `flint-40b-free`, `beam-free`, `seaglass-alpha-free`, `tidepool-alpha-free`, `hy4-flash-free`, `iceman-free`, `mimo-v2.6-flash-free`, `nemotron-3.5-super-vl-free` (đọc ảnh), `nemotron-3.5-lightning-free`.

### 2.1. Phân công

| Agent | Model chính | Dự phòng 1 | Dự phòng 2 | Phạm vi |
|---|---|---|---|---|
| **explorer** | `opencode/deepseek-v4.1-flash-free` | `opencode/big-pickle` | `openai/gpt-6-luna-fast` | Đọc/tìm code, tóm tắt cấu trúc. Chỉ đọc. |
| **db-engineer** | `openai/gpt-6.1-terra` | `openai/gpt-6.2-sol` | `opencode/flint-40b-free` | `database/`, migration, entity mapping, index, ràng buộc. |
| **be-engineer** | `openai/gpt-6.2-sol` | `openai/gpt-6.1-sol` | `opencode/deepseek-v4.1-flash-free` | `cafe-be/` — controller, service, repository, DTO, validation, security. |
| **fe-engineer** | `agy` + `gemini-4-hydrogen-high` (xem 2.2) | `openai/gpt-6.2-astra` | `opencode/beam-free` | `cafe-fe/` — component, hook, service (mock + thật), state, UI tiếng Việt. |
| **tester** | `openai/gpt-6.1-sol-fast` | `openai/gpt-6.1-terra-fast` | `opencode/deepseek-v4.1-flash-free` | Viết/chạy test, `./mvnw test`, `npm run lint`, `npm run build`. |
| **reviewer** | `openai/gpt-6.2-astra#high` | `openai/gpt-6.2-sol#high` | `opencode/big-pickle` | Review theo constitution: tiền nguyên VND, nhật ký, không xóa vật lý, tách nghiệp vụ khỏi UI. Chỉ đọc. |
| **docs-writer** | `opencode/big-pickle` | `opencode/deepseek-v4.1-flash-free` | `openai/gpt-6-luna-fast` | README, tài liệu API, cập nhật `specs/`. |
| **quick-fix** | `openai/gpt-6.2-sol-ultrafast` | `openai/gpt-5.6-sol-fast` | `opencode/hy4-flash-free` | Sửa lỗi build/lint nhỏ, đổi tên, chỉnh 1–2 file. |
| **gemini-hydrogen** (qua `agy`) | `gemini-4-hydrogen-high` | `gemini-4-hydrogen-xhigh` / `-medium` | — | Thiết kế UI/UX `cafe-fe/`, phân tích chéo DB ↔ BE ↔ FE, second opinion kiến trúc. Xem mục 2.2. |

Cuối cùng, nếu mọi dự phòng đều lỗi mới dùng `github-copilot/claude-sonnet-5.5` (code) hoặc `github-copilot/claude-haiku-5.5` (đọc), và báo người dùng.

### 2.2. Gọi agent qua `agy` (fe-engineer, gemini-hydrogen)

`fe-engineer` và `gemini-hydrogen` không chạy bằng tool subagent mà bằng CLI Antigravity (`agy`) qua tool shell, chế độ non-interactive:

```bash
# Task chỉ đọc (phân tích, review, second opinion)
agy -p "<prompt theo mẫu mục 4>" --model gemini-4-hydrogen-high --mode plan

# Task được sửa file (chỉ trong phạm vi đã giao)
agy -p "<prompt theo mẫu mục 4>" --model gemini-4-hydrogen-high --mode accept-edits

# Lấy conversation_id để retry đúng phiên: thêm --output-format json
agy -p "<prompt>" --model gemini-4-hydrogen-high --mode accept-edits --output-format json
# -> {"conversation_id":"...","status":"SUCCESS","response":"...","usage":{...}}

# Vòng retry: dùng đúng conversation_id (KHÔNG dùng -c khi có nhiều phiên agy song song)
agy --conversation <conversation_id> -p "<log lỗi + yêu cầu sửa>" --model gemini-4-hydrogen-high --mode accept-edits --output-format json
```

- Chạy từ thư mục gốc dự án; cần thêm thư mục thì dùng `--add-dir`.
- Task dài: chạy với `background: true` của tool shell, hoặc đặt `--print-timeout`.
- Cần kết quả có cấu trúc: thêm `--output-format json` (và `--json-schema` nếu cần).
- KHÔNG dùng `--dangerously-skip-permissions`. Chế độ headless tự từ chối lệnh shell chưa được phép; cấp quyền theo phiên bằng
  `--settings /tmp/opencode/agy-fe-settings.json` với nội dung dạng
  `{"permissions":{"allow":["command(npm)","command(npx)","command(node)","command(ls)","command(cat)","command(grep)"]}}`
  (cú pháp là tiền tố lệnh, không có `*`). Kiểm tra `denied_actions` trong JSON trả về.
- Danh sách model hiện có: `agy models`. Chọn mức: `low` (đọc/sửa nhỏ), `medium` (component đơn giản), `high` (mặc định cho fe-engineer), `xhigh` (màn hình phức tạp: POS, thanh toán).
- Nếu `agy` lỗi (status khác `SUCCESS`, hết quota, timeout) → giao lại cho dự phòng `openai/gpt-6.2-astra` qua tool subagent.
- **01/12/2026: `agy` hết quota cá nhân (429 RESOURCE_EXHAUSTED), reset khoảng 08/12/2026.** Tới lúc đó fe-engineer dùng `openai/gpt-6.2-astra`.
- **01/12/2026 (tối): OpenAI cũng hết hạn mức.** Chủ dự án duyệt dùng tạm `github-copilot/claude-sonnet-5.5` cho be/fe-engineer và reviewer cho tới khi OpenAI reset.
- **opencode CLI** (sub agent OpenAI/opencode khi điều phối từ Claude Code) không có trong PATH: `/opt/OpenCode/resources/opencode-cli run --auto --format json -m "openai/<model>#<variant>" "<prompt>"`; xem model bằng `... models`.
- **02/12/2026: OpenAI đã có hạn mức mới. Chủ dự án yêu cầu tiết kiệm token:** mặc định dùng bậc Cân bằng/Nhanh (`gpt-6.1-terra`, `gpt-6-astra`, `-fast`, `gpt-6-luna-fast`), variant `low`/`medium`. fe-engineer: `openai/gpt-6.1-terra` (UI/component), không dùng `gpt-6.2-astra` làm mặc định.
- **02/12/2026 (chiều): Chủ dự án yêu cầu KHÔNG dùng `gpt-6.2-*` và `gpt-6.1-sol` vì quá đắt**, kể cả cho tiền/kho/lương và review. Mặc định cho mọi sub agent (be/fe/reviewer): `openai/gpt-6.1-terra#medium`; việc nhẹ: `gpt-6-astra-fast`, `gpt-6-luna-fast`, `gpt-5.6-*-fast`. Chỉ nâng cấp khi bản rẻ đã thất bại 2 lần và phải hỏi chủ dự án trước.
- Kết quả từ `agy` vẫn PHẢI qua **reviewer** và **tester** như mọi sub agent khác.

> Ghi chú (kiểm tra 01/12/2026): `agy` + `gemini-4-hydrogen-low` (~8 giây), `openai/gpt-6.2-sol`, `openai/gpt-6.2-astra#high` và `opencode/deepseek-v4.1-flash-free` gọi thành công; `opencode/kimi-k3.1-pro` (trả phí) lỗi "Insufficient balance". Model lỗi (hết quota, lỗi provider) → chuyển ngay sang dự phòng kế tiếp.

---

## 3. Quy tắc giao việc

- **Một task = một agent = một vùng file.** Không cho hai agent sửa cùng file song song.
- Thứ tự phụ thuộc thường gặp: `db-engineer` → `be-engineer` → `fe-engineer` (FE có thể làm song song với BE nếu dùng mock service theo interface đã thống nhất).
- Khi chưa rõ code hiện tại, giao **explorer** trước rồi mới giao task triển khai.
- Sub agent không được tự mở rộng phạm vi; nếu cần sửa ngoài phạm vi, báo lại Orchestrator.
- Sub agent khởi tạo với ngữ cảnh trống, nên prompt phải đầy đủ đường dẫn file và quy ước liên quan.
- Mọi kết quả trả về PHẢI gồm: danh sách file đã sửa, tóm tắt thay đổi, lệnh kiểm tra đã chạy và kết quả.

## 4. Mẫu prompt giao task

```
Vai trò: <be-engineer | fe-engineer | gemini-hydrogen | ...>
Feature: specs/<feature>/ — Task: <ID trong tasks.md>
Mục tiêu: <mô tả ngắn>
Được phép sửa: <danh sách file/thư mục>
Không được sửa: <nếu có>
Nguyên tắc bắt buộc: <trích constitution liên quan>
Tiêu chí hoàn thành: <...>
Kiểm tra: <lệnh build/test>
Trả về: file đã sửa, tóm tắt, kết quả kiểm tra.
```

## 5. Lệnh kiểm tra chuẩn

- Backend: `cd cafe-be && ./mvnw test`
- Frontend: `cd cafe-fe && npm run lint && npm run build`
- Toàn bộ: `docker compose up --build`
