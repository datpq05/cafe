# Feature Specification: Web khách

**Feature Branch**: `012-fe-customer`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Canvas nhóm 2; API 003, 004, 005.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Đặt món tới khi nhận (Priority: P1)

**Why this priority**: luồng chính của khách.

**Independent Test**: từ quét QR tới hoàn thành trên điện thoại 390 px.

**Acceptance Scenarios**:

1. **Given** quét `/t/:qrToken`, **When** mở, **Then** hiện bàn và giữ bàn khi đặt; mã sai thì báo rõ.
2. **Given** giỏ rỗng, **When** đặt, **Then** nút khóa.
3. **Given** giá đổi lúc đặt, **When** máy chủ báo, **Then** hiện giá mới và hỏi lại.
4. **Given** chọn VNPAY, **When** quay về, **Then** hiện trạng thái lấy từ máy chủ, chờ tối đa 60 giây, có nút thử lại.
5. **Given** chọn trả tại quầy cho đơn tại chỗ, **When** đặt, **Then** sang theo dõi; mang đi thì không có lựa chọn này.
6. **Given** đang theo dõi, **When** pha chế đổi trạng thái, **Then** màn cập nhật không cần tải lại.
7. **Given** đóng trình duyệt rồi mở lại, **When** chưa đăng nhập, **Then** vẫn thấy đơn gần nhất qua mã theo dõi.

---

### User Story 2 - Tài khoản, điểm, quà, mã (Priority: P2)

**Acceptance Scenarios**:

1. **Given** đăng nhập OTP, **When** sai, hết hạn, gửi lại, **Then** đúng thông báo và đếm ngược.
2. **Given** áp mã, đổi điểm, dùng phiếu, **When** thành công hoặc bị từ chối, **Then** tổng và lý do hiện đúng.
3. **Given** đặt lại đơn cũ có món hết, **When** bấm, **Then** thêm món còn và liệt kê món thiếu.

**Why this priority**: giữ chân khách. **Independent Test**: một khách đi hết các màn.

---

### User Story 3 - Trang chủ, yêu thích, thông báo, đánh giá (Priority: P3)

**Acceptance Scenarios**:

1. **Given** trang chủ, **When** mở, **Then** có bán chạy, món mới, khuyến mãi đang chạy, điểm nếu đăng nhập.
2. **Given** thích món khi chưa đăng nhập, **When** bấm, **Then** mời đăng nhập rồi hoàn tất thao tác.

**Why this priority**: hoàn thiện. **Independent Test**: xem từng màn ở ba cỡ màn hình.

### Edge Cases

- Đơn tự hủy do hết hạn trả; bàn đã ngừng dùng; hai tab cùng giỏ.

## Requirements *(mandatory)*

- **FR-001**: PHẢI đủ bốn trạng thái ở mọi màn.
- **FR-002**: PHẢI không hiển thị "đã thanh toán" khi máy chủ chưa xác nhận.

## Success Criteria *(mandatory)*

- **SC-001**: Đặt một món từ QR tới thanh toán không quá 8 lần chạm, chưa tính trang VNPAY.
- **SC-002**: Dùng được hoàn toàn bằng bàn phím.

## Assumptions

- Không có ứng dụng di động riêng; thông báo chỉ trong web.
