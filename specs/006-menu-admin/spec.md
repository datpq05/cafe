# Feature Specification: Quản trị thực đơn, công thức và khuyến mãi

**Feature Branch**: `006-menu-admin`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Tài liệu dự án mục 25 đến 28, 30; ROADMAP D16.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Quản lý danh mục, món, size, tùy chọn (Priority: P1)

**Why this priority**: không có món thì không bán được.

**Independent Test**: tạo món mới đủ size và tùy chọn rồi đặt được từ POS.

**Acceptance Scenarios**:

1. **Given** quản lý, **When** tạo món với ba size, **Then** hiện trên thực đơn.
2. **Given** món đã có đơn, **When** xóa, **Then** 409 `PRODUCT_HAS_ORDERS`; ngừng bán thì được.
3. **Given** đổi giá, **When** xem đơn cũ, **Then** giá cũ giữ nguyên và nhật ký có giá trước, sau.
4. **Given** hai người sửa cùng món, **When** lưu bản cũ, **Then** 409 `STALE_DATA`.
5. **Given** ảnh giả đuôi PNG hoặc quá 2 MB, **When** tải lên, **Then** 400.
6. **Given** nhân bản món, **When** lưu, **Then** mã mới, gồm size, tùy chọn, công thức, ở trạng thái ngừng bán.
7. **Given** sắp xếp danh mục, **When** lưu thứ tự, **Then** web hiện theo thứ tự đó.

---

### User Story 2 - Công thức và giá vốn (Priority: P1)

**Why this priority**: kho trừ theo công thức.

**Independent Test**: Latte M cho giá vốn 13.900đ tại chỗ và 16.050đ mang đi với giá mẫu.

**Acceptance Scenarios**:

1. **Given** công thức, **When** lưu thay thế toàn bộ, **Then** các dòng cũ không còn.
2. **Given** lượng âm hoặc trùng nguyên liệu cùng kênh, **When** lưu, **Then** 400.
3. **Given** món đang pha, **When** đổi công thức, **Then** chỉ món bắt đầu sau đó dùng công thức mới.
4. **Given** mức đường 50%, **When** khai báo tỷ lệ, **Then** trừ kho nhân 50%.

---

### User Story 3 - Chương trình khuyến mãi (Priority: P2)

**Acceptance Scenarios**:

1. **Given** quản lý, **When** tạo mỗi loại ưu đãi với tham số đúng, **Then** lưu được.
2. **Given** `rule` sai cấu trúc theo loại, **When** lưu, **Then** 400 chỉ rõ trường.
3. **Given** chương trình đã có người dùng, **When** đổi loại hoặc giá trị, **Then** 409; tắt hoặc gia hạn thì được.
4. **Given** giờ kết thúc trước giờ bắt đầu trong ngày, **When** lưu, **Then** 400 vì chưa hỗ trợ qua nửa đêm.

**Why this priority**: áp dụng ở 005. **Independent Test**: tạo giờ vàng rồi áp được.

### Edge Cases

- Danh mục tắt thì món trong đó không bán; tên trùng; tùy chọn đang được dùng bị xóa thì chuyển sang không còn bán.

## Requirements *(mandatory)*

- **FR-001**: PHẢI cần `PRODUCT_MANAGE` cho mọi thao tác.
- **FR-002**: PHẢI lưu món cùng size và nhóm tùy chọn trong một giao dịch.
- **FR-003**: PHẢI kiểm tra nội dung ảnh, không tin đuôi và kiểu do máy khách gửi.
- **FR-004**: PHẢI có ít nhất một size đang bán mới được chuyển `ACTIVE`.

## Success Criteria *(mandatory)*

- **SC-001**: Tạo món đầy đủ bằng một yêu cầu.
- **SC-002**: 100% tình huống có kiểm thử.

## Assumptions

- Nhập món từ Excel và món theo mùa tự động ngoài phạm vi.
