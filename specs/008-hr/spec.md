# Feature Specification: Nhân viên, phân quyền, ca và chấm công

**Feature Branch**: `008-hr`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Tài liệu dự án mục 32, 33; canvas Staff, Roles, Schedule, Attendance, MyShift; ROADMAP D18.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Nhân viên và phân quyền (Priority: P1)

**Why this priority**: mọi thao tác phụ thuộc quyền.

**Independent Test**: tạo thu ngân, đặt mật khẩu và PIN, đổi vai trò, cho nghỉ.

**Acceptance Scenarios**:

1. **Given** chủ quán, **When** tạo nhân viên, **Then** nhận mật khẩu tạm hiện một lần; phải đổi ở lần đăng nhập đầu.
2. **Given** cho nghỉ việc, **When** dùng phiên cũ, **Then** 401; ca chưa tới bị hủy.
3. **Given** nhân viên cuối cùng có `USER_MANAGE`, **When** bỏ quyền hoặc cho nghỉ, **Then** 409 `LAST_ADMIN`.
4. **Given** chủ quán, **When** đổi bảng phân quyền, **Then** có hiệu lực ngay, có nhật ký.
5. **Given** không phải chủ quán, **When** xem mức lương người khác, **Then** không thấy.
6. **Given** tăng lương từ ngày X, **When** lưu, **Then** mức cũ kết thúc ngày X−1.

---

### User Story 2 - Xếp ca, đổi ca, nghỉ phép (Priority: P1)

**Acceptance Scenarios**:

1. **Given** tuần trống, **When** chép tuần trước, **Then** bỏ qua người nghỉ việc và nghỉ phép, báo danh sách bỏ qua.
2. **Given** ca chồng giờ, **When** xếp, **Then** 409 chỉ rõ người và ngày.
3. **Given** lịch nháp, **When** công bố, **Then** nhân viên thấy; nháp thì không thấy.
4. **Given** thiếu người theo `min_staff`, **When** xem tuần, **Then** có cảnh báo, không chặn.
5. **Given** xin đổi ca được đồng nghiệp đồng ý, **When** quản lý duyệt, **Then** ca chuyển; chồng giờ thì 409.
6. **Given** nghỉ phép được duyệt, **When** xếp ca ngày đó, **Then** 409 `ON_LEAVE`.

**Why this priority**: vận hành hằng tuần. **Independent Test**: xếp, công bố, đổi một ca.

---

### User Story 3 - Chấm công (Priority: P1)

**Acceptance Scenarios**:

1. **Given** có ca, **When** chấm vào, **Then** gắn đúng ca gần nhất trong 60 phút trước tới hết ca.
2. **Given** không có ca, **When** chấm vào, **Then** vẫn ghi, gắn cờ ngoài ca.
3. **Given** đã chấm vào, **When** chấm vào lần nữa, **Then** 409.
4. **Given** quên chấm ra, **When** quản lý sửa kèm lý do, **Then** lưu và có nhật ký.
5. **Given** ngày còn người thiếu giờ ra, **When** duyệt cả ngày, **Then** duyệt người hợp lệ, liệt kê người còn thiếu.
6. **Given** công đã duyệt, **When** sửa, **Then** 409.
7. **Given** vào 06:42 cho ca 06:30, cho phép 5 phút, **When** tính, **Then** thiếu 12 phút; vào 06:34 thì thiếu 0.

**Why this priority**: đầu vào của lương. **Independent Test**: lặp lại bảng trên canvas Attendance.

### Edge Cases

- Ca qua nửa đêm; hai ca liền nhau; quên chấm ra sang ngày sau; đổi ca sau khi đã chấm công: từ chối.

## Requirements *(mandatory)*

- **FR-001**: PHẢI đặt mật khẩu tối thiểu 8 ký tự, PIN 4 đến 6 số; PIN không trùng chuỗi lặp hoặc 1234.
- **FR-002**: PHẢI chỉ nhân viên tự chấm công cho mình; quản lý sửa hộ phải có lý do.
- **FR-003**: PHẢI ghi địa chỉ IP lúc chấm công; kiểm tra Wi-Fi quán bằng danh sách IP trong cài đặt, để trống thì bỏ qua.

## Success Criteria *(mandatory)*

- **SC-001**: Không tồn tại hai ca hoặc hai lượt chấm công chồng nhau của một người.
- **SC-002**: 100% tình huống có kiểm thử.

## Assumptions

- Không chấm công bằng vị trí hay khuôn mặt.
