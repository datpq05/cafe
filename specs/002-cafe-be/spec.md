# Feature Specification: Nền tảng backend cafe-be

**Feature Branch**: `002-cafe-be`

**Created**: 2026-12-01

**Status**: Draft

**Input**: User description: "tạo folder cafe-be sử dụng techstack springboot phù hợp"; dependency đã duyệt, dùng MapStruct, DTO là class.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Nhân viên đăng nhập và chỉ làm được việc có quyền (Priority: P1)

Nhân viên đăng nhập bằng tài khoản, hệ thống biết ai đang thao tác và chỉ cho phép việc đúng quyền.

**Why this priority**: mọi nghiệp vụ và nhật ký đều cần biết người thao tác.

**Independent Test**: đăng nhập bằng ba vai trò rồi thử đổi trạng thái món.

**Acceptance Scenarios**:

1. **Given** tài khoản đúng, **When** đăng nhập, **Then** nhận phiên làm việc và danh sách quyền.
2. **Given** sai mật khẩu hoặc không có tài khoản, **When** đăng nhập, **Then** nhận cùng một thông báo lỗi.
3. **Given** nhân viên không có quyền sửa món, **When** đổi trạng thái món, **Then** bị từ chối.
4. **Given** quản lý có quyền, **When** đổi trạng thái món, **Then** thành công và nhật ký ghi đúng người.
5. **Given** nhân viên vừa nghỉ việc, **When** dùng phiên cũ, **Then** bị từ chối.
6. **Given** nhân viên phục vụ, **When** truy vấn phiếu lương, **Then** chỉ thấy phiếu của mình.

---

### User Story 2 - Xem thực đơn (Priority: P2)

Khách và màn POS lấy danh mục, món, size và giá.

**Why this priority**: là API đầu tiên FE cần để bỏ dữ liệu giả.

**Independent Test**: gọi danh sách món không đăng nhập, lọc theo danh mục và tên.

**Acceptance Scenarios**:

1. **Given** món đang bán và tạm hết, **When** xem thực đơn, **Then** thấy cả hai kèm trạng thái; món ngừng bán bị ẩn.
2. **Given** từ khóa hoặc danh mục, **When** lọc, **Then** chỉ trả món khớp, có phân trang.
3. **Given** mã món không tồn tại, **When** xem chi tiết, **Then** báo không tìm thấy.

---

### User Story 3 - Cả nhóm chạy được bằng một lệnh (Priority: P3)

Thành viên chỉ cần Docker để chạy database và backend.

**Why this priority**: bài tập lớn của nhóm, mỗi người một máy.

**Independent Test**: chạy từ máy sạch và mở tài liệu API.

**Acceptance Scenarios**:

1. **Given** Docker đang chạy, **When** khởi động hệ thống, **Then** lược đồ được tạo và API trả lời.
2. **Given** thiếu khóa bí mật, **When** khởi động, **Then** dừng với lỗi rõ ràng.

### Edge Cases

- Lỗi quy tắc từ database trả về mã nghiệp vụ, không lộ câu lệnh SQL.
- Kết nối trong pool không giữ lại người thao tác của yêu cầu trước.
- Thông báo thanh toán thành công đến sau khi giao dịch đã đánh dấu thất bại.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: PHẢI xác thực nhân viên và đọc quyền mới nhất ở mỗi yêu cầu.
- **FR-002**: PHẢI khai báo người thao tác cho mọi giao dịch dữ liệu.
- **FR-003**: PHẢI dùng tài khoản dữ liệu hạn chế, tách khỏi tài khoản thay đổi lược đồ.
- **FR-004**: PHẢI trả lỗi theo một cấu trúc thống nhất có mã.
- **FR-005**: PHẢI cung cấp API xem thực đơn và đổi trạng thái món.
- **FR-006**: PHẢI có kênh realtime; kênh nội bộ chỉ cho nhân viên.
- **FR-007**: PHẢI lưu được giao dịch và thông báo của cổng thanh toán thử, kể cả đến muộn.
- **FR-008**: KHÔNG ĐƯỢC chứa bí mật trong mã nguồn.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% tình huống chấp nhận có kiểm thử tự động, trừ khởi động bằng Docker kiểm tra thủ công.
- **SC-002**: Từ máy có Docker, chạy được hệ thống bằng không quá 3 lệnh.
- **SC-003**: Không có yêu cầu nào ghi dữ liệu nhạy cảm mà nhật ký thiếu người thao tác.

## Assumptions

- Bài tập lớn: chưa gửi SMS, email; luồng VNPAY, đơn hàng và tài khoản khách là các tính năng sau.
- Giao diện FE chưa được nối trong tính năng này.
