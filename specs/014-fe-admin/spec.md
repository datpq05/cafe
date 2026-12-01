# Feature Specification: Trang quản trị

**Feature Branch**: `014-fe-admin`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Canvas nhóm 3 đến 6; API 005 đến 010.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Tổng quan, đơn, thực đơn (Priority: P1)

**Why this priority**: dùng hằng ngày.

**Independent Test**: tạo món mới và thấy trên POS.

**Acceptance Scenarios**:

1. **Given** quản lý, **When** mở tổng quan, **Then** thấy số trong ngày và việc cần xử lý, bấm được tới đúng màn.
2. **Given** sửa món mà người khác vừa sửa, **When** lưu, **Then** báo, cho tải bản mới, không mất nội dung.
3. **Given** rời form chưa lưu, **When** chuyển trang, **Then** hỏi lại.

---

### User Story 2 - Kho và nhà cung cấp (Priority: P1)

**Acceptance Scenarios**:

1. **Given** phiếu nhập, **When** chọn đơn vị thùng, **Then** hiện quy đổi và thành tiền do máy chủ tính khi lưu.
2. **Given** ghi phiếu, **When** xác nhận, **Then** cảnh báo không sửa được.
3. **Given** kiểm kho, **When** nhập, **Then** không hiện số hệ thống trước khi nhập số thực tế.

**Why this priority**: giá vốn. **Independent Test**: nhập, kiểm, hủy, trả nợ.

---

### User Story 3 - Nhân sự và lương (Priority: P1)

**Acceptance Scenarios**:

1. **Given** lưới ca, **When** đổi ô, **Then** lưu, lỗi chồng ca hiện tại ô đó; dùng được bằng bàn phím.
2. **Given** chủ quán, **When** tính, chốt, trả lương, **Then** từng bước có xác nhận.
3. **Given** quản lý, **When** mở menu, **Then** không thấy lương và lãi lỗ.

**Why this priority**: yêu cầu chính. **Independent Test**: xếp ca tới trả lương.

---

### User Story 4 - Báo cáo, thu chi, hệ thống (Priority: P2)

**Acceptance Scenarios**:

1. **Given** báo cáo, **When** lọc, **Then** biểu đồ và bảng cùng số; có bản bảng thay biểu đồ cho trình đọc màn hình.
2. **Given** đảo phiếu chi, **When** xác nhận, **Then** hiện cả hai phiếu.
3. **Given** hóa đơn điện tử, **When** xem, **Then** luôn có chữ "Mô phỏng".

**Why this priority**: theo dõi. **Independent Test**: đối chiếu với API.

### Edge Cases

- Danh sách dài, phân trang và bộ lọc giữ trong URL; quyền đổi khi đang mở trang.

## Requirements *(mandatory)*

- **FR-001**: Danh sách PHẢI phân trang, lọc ở máy chủ.
- **FR-002**: Thao tác không hoàn tác PHẢI xác nhận và nêu hậu quả.
- **FR-003**: Số liệu tiền chỉ hiển thị giá trị từ máy chủ, trừ phần xem trước có ghi rõ là tạm tính.

## Success Criteria *(mandatory)*

- **SC-001**: Mỗi màn canvas nhóm 3 đến 6 có route hoạt động.
- **SC-002**: Đạt kiểm tra ở 1366x768, 1440x900, 1920x1080.

## Assumptions

- Biểu đồ vẽ bằng CSS và SVG tự viết, không thêm thư viện.
