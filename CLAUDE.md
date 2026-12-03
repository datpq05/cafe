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
| **Orchestrator** | `openai/gpt-6.1-terra#medium` |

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
| `github-copilot` | Model giá thấp cho điều phối dự phòng và sub agent. | Ưu tiên tiết kiệm quota; kiểm tra giá và hạn mức trước khi dùng. |
| `openai` | Dùng cho điều phối, triển khai, test và review theo bảng phân công. | Chọn model theo độ khó và hạn mức thực tế. |
| `opencode` | Chỉ model được xác nhận miễn phí trong danh mục hiện tại: explorer, việc nhẹ, dự phòng. | Không dùng model trả phí. |

**Chính sách model:** phân bổ `gpt-6.1-terra`, `gpt-6-sol`, `gpt-6-astra` và
`gpt-6-luna` theo vai trò và độ khó trong bảng dưới; ưu tiên variant `low`/`medium`.
Việc nhẹ có thể dùng `openai/gpt-6.1-terra-fast#low` hoặc `openai/gpt-6-luna-fast#low`.
Không dùng `gpt-6.2-*` hoặc `gpt-6.1-sol*` cho sub agent, kể cả dự phòng, trừ khi
model tiết kiệm đã thất bại hai lần và chủ dự án chấp thuận nâng cấp. Tên `-fast`
không bảo đảm giá rẻ hơn: kiểm tra giá/quota thực tế trước khi chọn.

**Model opencode miễn phí đã thấy trong danh mục ngày 03/12/2026:** `deepseek-v4.1-flash-free`,
`big-pickle`, `flint-40b-free`, `seaglass-alpha-free`, `tidepool-alpha-free`,
`hy4-flash-free`, `iceman-free`, `mimo-v2.6-flash-free`, `nemotron-3.5-super-vl-free`,
`nemotron-3.5-lightning-free`. Xác nhận lại danh mục và quota trước khi giao việc.

### 2.1. Phân công

| Agent | Model chính | Dự phòng 1 | Dự phòng 2 | Phạm vi |
|---|---|---|---|---|
| **explorer** | `opencode/deepseek-v4.1-flash-free` | `opencode/flint-40b-free` | `github-copilot/claude-haiku-5.5` | Đọc/tìm code, tóm tắt cấu trúc. Chỉ đọc. |
| **db-engineer** | `openai/gpt-6.1-terra#medium` | `opencode/flint-40b-free` | `github-copilot/mai-code-2-flash` | `database/`, migration, entity mapping, index, ràng buộc. |
| **be-engineer** | `openai/gpt-6-sol#medium` | `openai/gpt-6.1-terra#medium` | `opencode/deepseek-v4.1-flash-free` | `cafe-be/` — controller, service, repository, DTO, validation, security. |
| **fe-engineer** | `github-copilot/mai-code-2-flash` | `openai/gpt-6.1-terra#medium` | `opencode/mimo-v2.6-flash-free` | `cafe-fe/` — component, hook, service, state, UI tiếng Việt; làm sau backend. |
| **tester** | `github-copilot/gpt-6-luna` | `openai/gpt-6-sol-fast#medium` | `opencode/deepseek-v4.1-flash-free` | Viết/chạy test, `./mvnw test`, `npm run lint`, `npm run build`. |
| **reviewer** | `openai/gpt-6-astra#medium` | `openai/gpt-6.1-terra#medium` | `github-copilot/claude-haiku-5.5` | Review theo constitution: tiền nguyên VND, nhật ký, không xóa vật lý, tách nghiệp vụ khỏi UI. Chỉ đọc. |
| **docs-writer** | `opencode/big-pickle` | `github-copilot/claude-haiku-5.5` | `openai/gpt-6-luna-fast#low` | README, tài liệu API, cập nhật `specs/`. |
| **quick-fix** | `opencode/hy4-flash-free` | `github-copilot/mai-code-2-flash` | `openai/gpt-6-luna-fast#low` | Sửa lỗi build/lint nhỏ, đổi tên, chỉnh 1–2 file. |
| **architecture-reviewer** | `openai/gpt-6-astra#medium` | `opencode/big-pickle` | `github-copilot/claude-haiku-5.5` | Phân tích chéo DB ↔ BE ↔ FE, góp ý kiến trúc. Chỉ đọc. |

Khi cần dùng Copilot, ưu tiên `github-copilot/claude-haiku-5.5`,
`github-copilot/mai-code-2-flash` hoặc `github-copilot/gpt-6-luna`. Đây là những model
có giá niêm yết thấp trong danh mục ngày 03/12/2026; chi phí/quota thực tế phụ thuộc gói.
Orchestrator dự phòng: `github-copilot/claude-haiku-5.5`, sau đó `opencode/big-pickle`.

### 2.2. Thực thi và dự phòng

- Dùng cơ chế subagent của môi trường với đúng model trong bảng; nếu không hỗ trợ chọn
  provider hoặc model thì báo rõ, không giả định cấu hình trong tài liệu tự áp dụng.
- Khi model lỗi hoặc hết quota, chuyển theo thứ tự dự phòng. Với tác vụ tiền, kho, lương,
  bảo mật hoặc đồng thời, vẫn phải qua review độc lập và kiểm thử, kể cả khi dùng model miễn phí.
- Khi điều phối từ Claude Code, nếu cần dùng CLI OpenCode thì kiểm tra đường dẫn và cú pháp
  `opencode ... --help` tại máy trước; không tự động bỏ qua các quyền bảo vệ.

> Danh mục model được kiểm tra ngày 03/12/2026; việc model xuất hiện trong danh mục không bảo đảm còn quota hoặc gọi thành công. Khi lỗi, chuyển theo bảng dự phòng và báo người dùng nếu cần dùng Copilot.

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
Vai trò: <be-engineer | fe-engineer | architecture-reviewer | ...>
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
