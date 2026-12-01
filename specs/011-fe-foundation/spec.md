# Feature Specification: Nền tảng FE

**Feature Branch**: `011-fe-foundation`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Tài liệu dự án mục 3, 4, 39 đến 43, 47, 48; constitution I, II, VI.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Ba không gian và đăng nhập nhân viên (Priority: P1)

**Why this priority**: mọi màn cần khung.

**Independent Test**: vào web khách, POS, quản trị với ba vai trò.

**Acceptance Scenarios**:

1. **Given** chưa đăng nhập, **When** mở `/pos` hoặc `/admin`, **Then** về đăng nhập rồi quay lại đúng trang.
2. **Given** phục vụ, **When** mở `/admin/payroll`, **Then** màn không có quyền; menu không hiện mục đó.
3. **Given** phiên hết hạn, **When** gọi API, **Then** về đăng nhập, giữ giỏ hàng.
4. **Given** mất mạng, **When** thao tác ghi, **Then** báo chưa lưu và giữ nội dung đã nhập.

---

### User Story 2 - Nối thực đơn thật (Priority: P1)

**Acceptance Scenarios**:

1. **Given** API, **When** mở thực đơn, **Then** hiện món thật, giá VND, chữ tiếng Việt; không còn USD.
2. **Given** đang tải, lỗi, trống, **When** mở, **Then** đúng trạng thái.
3. **Given** tìm và lọc, **When** đổi, **Then** gọi API có trễ 300 ms và giữ trong URL.

**Why this priority**: bỏ dữ liệu giả. **Independent Test**: tắt API, bật API.

---

### User Story 3 - Thư viện thành phần (Priority: P1)

**Acceptance Scenarios**:

1. **Given** bàn phím, **When** đi hết thành phần, **Then** dùng được, thấy tiêu điểm; hộp thoại giữ và trả tiêu điểm.
2. **Given** chữ và nền, **When** đo, **Then** đạt tương phản của constitution.

**Why this priority**: dùng ở mọi màn. **Independent Test**: trang `/dev/ui` chỉ có ở môi trường phát triển.

### Edge Cases

- Realtime đứt: tự nối lại, tải lại dữ liệu khi nối được. Bấm nút gửi hai lần.

## Requirements *(mandatory)*

- **FR-001**: PHẢI có một hàm định dạng tiền, ngày, giờ.
- **FR-002**: Component KHÔNG gọi API trực tiếp; đi qua `services/` và hook truy vấn.
- **FR-003**: PHẢI giữ khả năng chạy bằng mock cùng interface với service thật.
- **FR-004**: PHẢI gửi `Idempotency-Key` mới cho mỗi ý định, giữ nguyên khi thử lại.
- **FR-005**: Quyền ở FE chỉ để ẩn hiện, không thay máy chủ.

## Success Criteria *(mandatory)*

- **SC-001**: `npm run lint`, `npm run build`, kiểm thử đạt.
- **SC-002**: Không còn chuỗi `$` hoặc tiếng Anh trên màn khách.

## Assumptions

- Token giữ trong `sessionStorage` vì là bài tập lớn; ghi rõ rủi ro trong README.
