# Feature Specification: POS, pha chế và gọi số

**Feature Branch**: `013-fe-pos`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Canvas nhóm 1 và MyShift; API 003, 004, 005, 008.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Thu ngân bán hàng trọn ca (Priority: P1)

**Why this priority**: màn dùng nhiều nhất.

**Independent Test**: mở ca, bán tại chỗ và mang đi, thu hai hình thức, chốt ca.

**Acceptance Scenarios**:

1. **Given** chưa mở ca, **When** vào POS, **Then** dẫn tới mở ca; vẫn cho tạo đơn và thu không tiền mặt.
2. **Given** chọn món có tùy chọn bắt buộc, **When** chạm, **Then** mở bảng chọn; món không có tùy chọn thì thêm ngay.
3. **Given** món thiếu nguyên liệu, **When** chọn, **Then** cảnh báo nhưng thêm được; món tạm hết thì không chọn được.
4. **Given** khách đưa tiền, **When** nhập, **Then** thấy tiền thối; thiếu thì khóa nút.
5. **Given** chọn VNPAY, **When** hiện QR, **Then** tự chuyển khi nhận tiền, có nút hủy chờ.
6. **Given** bấm thu hai lần, **When** gửi, **Then** chỉ một giao dịch.
7. **Given** chốt ca, **When** đếm theo mệnh giá, **Then** không hiện số phải có trước khi nhập xong.

---

### User Story 2 - Pha chế và màn gọi số (Priority: P1)

**Acceptance Scenarios**:

1. **Given** đơn mới, **When** xác nhận, **Then** hiện trên KDS trong 2 giây, có âm báo bật tắt được.
2. **Given** quá giờ, **When** xem, **Then** có chữ và biểu tượng, không chỉ màu.
3. **Given** đơn sẵn sàng, **When** màn gọi số mở, **Then** số mới nổi bật, không hiện tên khách.
4. **Given** đứt mạng, **When** nối lại, **Then** danh sách đúng hiện trạng.

**Why this priority**: vận hành. **Independent Test**: hai trình duyệt.

---

### User Story 3 - Bàn, tách, gộp, hoàn, duyệt PIN (Priority: P2)

**Acceptance Scenarios**:

1. **Given** sơ đồ bàn, **When** đổi trạng thái, **Then** cập nhật realtime.
2. **Given** tách theo món hoặc chia đều, **When** xác nhận, **Then** tổng không đổi.
3. **Given** thao tác cần duyệt, **When** nhập PIN sai hoặc bị khóa, **Then** báo đúng, không mất nội dung.
4. **Given** hoàn tiền, **When** xác nhận, **Then** hỏi lại, hiện số còn hoàn được.

**Why this priority**: trường hợp ít hơn. **Independent Test**: mỗi thao tác một lần.

---

### User Story 4 - Nhân viên xem ca của mình (Priority: P3)

**Acceptance Scenarios**:

1. **Given** nhân viên, **When** mở `/me`, **Then** chấm công, lịch, xin đổi, xin nghỉ, phiếu lương của mình.

**Why this priority**: bổ trợ. **Independent Test**: một nhân viên phục vụ.

### Edge Cases

- Hai thu ngân mở cùng một đơn: dữ liệu cũ bị từ chối thì tải lại và báo.

## Requirements *(mandatory)*

- **FR-001**: PHẢI dùng được bằng cảm ứng và bàn phím ở 1366x768.
- **FR-002**: PHẢI in hóa đơn khổ 80 mm bằng trình duyệt.
- **FR-003**: Kéo thả đơn phải có cách làm bằng nút.

## Success Criteria *(mandatory)*

- **SC-001**: Bán một đơn hai món tiền mặt không quá 8 lần chạm.

## Assumptions

- Không bán hàng khi mất mạng; canvas States nói lưu cục bộ nhưng nằm ngoài phạm vi bài tập lớn.
