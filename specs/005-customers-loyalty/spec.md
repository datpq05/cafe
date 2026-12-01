# Feature Specification: Khách hàng, điểm và áp dụng ưu đãi

**Feature Branch**: `005-customers-loyalty`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Tài liệu dự án mục 13 đến 17, 28, 31, 37; ROADMAP D06 đến D09, D13.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Khách đăng nhập và quản lý tài khoản (Priority: P1)

**Why this priority**: điểm và lịch sử cần biết khách là ai.

**Independent Test**: lấy OTP ở log, đăng nhập, sửa hồ sơ, xem đơn của mình.

**Acceptance Scenarios**:

1. **Given** số điện thoại, **When** xin OTP, **Then** phản hồi giống nhau dù số đã có tài khoản hay chưa.
2. **Given** OTP sai 5 lần hoặc quá 5 phút, **When** thử, **Then** bị từ chối, phải xin mã mới; tối đa 3 mã mỗi 10 phút.
3. **Given** OTP đúng, **When** xác nhận, **Then** nhận token `CUSTOMER`; mã không dùng lại được.
4. **Given** khách A, **When** xem đơn khách B, **Then** 404.
5. **Given** đặt đơn khi chưa đăng nhập rồi đăng nhập bằng mã theo dõi, **When** nhận đơn, **Then** đơn gắn khách nếu đơn chưa có khách và chưa trả.
6. **Given** khách có mật khẩu, **When** đăng nhập bằng số điện thoại và mật khẩu, **Then** thành công.

---

### User Story 2 - Tích điểm, đổi quà (Priority: P1)

**Why this priority**: yêu cầu chính của bài.

**Independent Test**: hoàn thành đơn 110.000đ, thấy 11 điểm, đổi quà.

**Acceptance Scenarios**:

1. **Given** đơn hoàn thành và đã trả, **When** xem điểm, **Then** cộng một lần.
2. **Given** 240 điểm, **When** đổi quà 300, **Then** 409 `POINTS_INSUFFICIENT`.
3. **Given** phiếu quà còn hạn, **When** dùng trên đơn của mình, **Then** giảm; đơn hủy thì phiếu trả lại.
4. **Given** quản lý điều chỉnh điểm, **When** thiếu lý do, **Then** 400.
5. **Given** chi vượt 2.500.000đ, **When** xem hạng, **Then** Vàng và tiến độ tới Bạch kim.

---

### User Story 3 - Áp mã và ưu đãi hạng (Priority: P1)

**Why this priority**: ảnh hưởng trực tiếp tới tiền.

**Independent Test**: áp từng loại khuyến mãi trên POS và web.

**Acceptance Scenarios**:

1. **Given** khách hạng Vàng, **When** gắn vào đơn, **Then** tự giảm 5%.
2. **Given** mã không dùng chung, **When** áp, **Then** ưu đãi hạng bị gỡ; gỡ mã thì có lại.
3. **Given** giờ vàng và nhiều chương trình, **When** thanh toán, **Then** chọn chương trình giảm nhiều nhất.
4. **Given** mua 2 tặng 1, **When** có 3 món, **Then** giảm món rẻ nhất trong nhóm áp dụng.
5. **Given** tặng topping, **When** đơn không có topping, **Then** 409.
6. **Given** combo 89.000đ gồm Latte và bánh, **When** đủ món, **Then** giảm phần chênh.
7. **Given** mã hết lượt cùng lúc hai người dùng, **When** xử lý, **Then** một người được.
8. **Given** tắt mã, hết hạn, sai kênh, chưa đủ tối thiểu, **When** áp, **Then** mã lỗi tương ứng.

---

### User Story 4 - Yêu thích, thông báo, đánh giá (Priority: P3)

**Acceptance Scenarios**:

1. **Given** món, **When** thích hai lần, **Then** chỉ một bản ghi.
2. **Given** đơn chuyển sẵn sàng, **When** khách mở thông báo, **Then** thấy tin mới.
3. **Given** chưa mua món, **When** đánh giá, **Then** 409; đã hoàn thành thì được một lần mỗi đơn.

**Why this priority**: bổ trợ. **Independent Test**: đi hết một vòng của một khách.

### Edge Cases

- Đổi số điện thoại trùng người khác; khách bị khóa; quên mật khẩu bằng OTP.
- Gắn khách vào đơn đã trả: từ chối.

## Requirements *(mandatory)*

- **FR-001**: PHẢI băm OTP và mật khẩu; OTP chỉ in log ở profile `dev`.
- **FR-002**: PHẢI tính giá trị ưu đãi ở một lớp thuần, không truy cập database, để kiểm thử riêng.
- **FR-003**: PHẢI chỉ cho khách thấy dữ liệu của mình.
- **FR-004**: PHẢI tạo thông báo khi đơn xác nhận, đang pha, sẵn sàng, thanh toán, cộng điểm, phiếu sắp hết hạn 3 ngày.

## Success Criteria *(mandatory)*

- **SC-001**: Điểm mỗi khách luôn bằng tổng sổ điểm.
- **SC-002**: Mọi loại khuyến mãi có kiểm thử đúng và bị từ chối.

## Assumptions

- Đăng nhập Google để sau. Địa chỉ, thẻ đã lưu ngoài phạm vi.
