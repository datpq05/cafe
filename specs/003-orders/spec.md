# Feature Specification: Đơn hàng, bàn và pha chế

**Feature Branch**: `003-orders`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Tài liệu dự án mục 9, 10, 11, 19, 20, 21, 23; ROADMAP D01 đến D05, D10, D12, G01 đến G07.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Nhân viên tạo đơn tại chỗ và mang đi (Priority: P1)

Nhân viên chọn kênh, bàn, món, tùy chọn, ghi chú và gửi đơn.

**Why this priority**: lõi bán hàng.

**Independent Test**: tạo một đơn mỗi kênh, sửa món, xác nhận đơn tại chỗ.

**Acceptance Scenarios**:

1. **Given** bàn 05, **When** tạo đơn hai Latte size M thêm trân châu, **Then** tổng là 124.000đ và trả mã đơn.
2. **Given** kênh mang đi, **When** tạo đơn, **Then** có số gọi trong ngày, không có bàn.
3. **Given** món tạm hết, **When** thêm món, **Then** 409 `PRODUCT_UNAVAILABLE` và không món nào trong yêu cầu được lưu.
4. **Given** cùng `Idempotency-Key`, **When** gửi hai lần, **Then** chỉ có một đơn.
5. **Given** mang đi chưa trả, **When** xác nhận, **Then** 409 `PAYMENT_REQUIRED`.
6. **Given** đơn đã trả, **When** sửa món, **Then** 409 `ORDER_LOCKED`.
7. **Given** nhóm tùy chọn bắt buộc, **When** thiếu, **Then** 400.

---

### User Story 2 - Khách tự đặt qua web và QR bàn (Priority: P1)

Khách chưa đăng nhập đặt được; quét QR thì vào đúng bàn.

**Why this priority**: yêu cầu chính của web khách.

**Independent Test**: đặt một đơn bằng mã QR và một đơn mang đi, theo dõi bằng mã riêng.

**Acceptance Scenarios**:

1. **Given** mã QR hợp lệ, **When** đặt, **Then** đơn gắn bàn, nguồn `QR`, trả mã theo dõi.
2. **Given** bàn có đơn QR đang mở còn sửa được của cùng mã theo dõi, **When** gọi thêm, **Then** món vào đơn đó (D03).
3. **Given** mã theo dõi sai, **When** xem đơn, **Then** 404, không lộ đơn có tồn tại hay không.
4. **Given** món thiếu nguyên liệu, **When** đặt từ web, **Then** 409 `PRODUCT_UNAVAILABLE` (D05).
5. **Given** kênh bị tắt trong cài đặt, **When** đặt, **Then** 409 `CHANNEL_CLOSED`.

---

### User Story 3 - Quầy pha chế xử lý đơn (Priority: P1)

Pha chế thấy đơn theo thứ tự, bắt đầu, báo xong; khách thấy trạng thái ngay.

**Why this priority**: đơn chỉ có giá trị khi được pha.

**Independent Test**: xác nhận đơn, bắt đầu, báo xong, xem kho bị trừ và tin realtime.

**Acceptance Scenarios**:

1. **Given** đơn xác nhận, **When** bắt đầu pha, **Then** mọi món vào `PREPARING`, kho trừ đúng một lần.
2. **Given** hai máy cùng bấm bắt đầu, **When** xử lý, **Then** một thành công, một nhận 409, kho trừ một lần.
3. **Given** đơn quá thời gian pha, **When** xem hàng chờ, **Then** có cờ quá giờ và đứng đầu.
4. **Given** món thêm sau khi đang pha, **When** bắt đầu món đó, **Then** chỉ món đó bị trừ kho.
5. **Given** nhân viên không có `KITCHEN_UPDATE`, **When** bắt đầu, **Then** 403.

---

### User Story 4 - Bàn, tách, gộp, chuyển, hủy (Priority: P2)

**Why this priority**: cần cho vận hành tại chỗ.

**Independent Test**: chuyển bàn, tách một món, gộp hai đơn, hủy đơn đã pha bằng PIN.

**Acceptance Scenarios**:

1. **Given** đơn bàn 05, **When** tách một món, **Then** hai đơn cộng lại bằng tổng cũ, đơn con trỏ đơn gốc.
2. **Given** hai đơn chưa thu cùng kênh, **When** gộp, **Then** đơn rỗng bị hủy kèm lý do.
3. **Given** một đơn đã thu một phần, **When** gộp, **Then** 409.
4. **Given** đơn đã pha, **When** thu ngân hủy không có duyệt, **Then** 403; có PIN quản lý thì được và nhật ký ghi người duyệt.
5. **Given** mã duyệt đã dùng, hết hạn hoặc của thao tác khác, **When** dùng, **Then** 403 `APPROVAL_INVALID`.
6. **Given** PIN sai 5 lần, **When** thử tiếp, **Then** 423 trong 5 phút.
7. **Given** bàn trùng giờ đã đặt, **When** đặt bàn, **Then** 409.
8. **Given** bàn chờ dọn, **When** báo đã dọn, **Then** bàn trống.

### Edge Cases

- Mã QR của bàn ngừng dùng; bàn bị xóa khỏi sơ đồ khi còn đơn.
- Sản phẩm đổi giá giữa lúc khách xem và lúc đặt: trả 409 `PRICE_CHANGED` nếu máy khách gửi tổng dự kiến và lệch.
- Token khách có `sub` trùng mã nhân viên không vào được API nhân viên.
- Đơn web chưa trả quá 30 phút ở `PENDING` tự hủy, trừ khi còn giao dịch chờ.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: PHẢI vá G01 đến G07.
- **FR-002**: PHẢI tạo đơn cùng các món trong một giao dịch, tất cả hoặc không gì cả.
- **FR-003**: PHẢI chỉ dùng giá, tên, tồn từ database; không nhận giá từ máy khách.
- **FR-004**: PHẢI phát tin realtime sau khi lưu thành công.
- **FR-005**: PHẢI giới hạn 20 dòng món và 20 đơn vị mỗi dòng cho đơn web và QR; 10 đơn mỗi 10 phút mỗi IP.
- **FR-006**: PHẢI trả lịch sử trạng thái gồm người làm và thời điểm.
- **FR-007**: PHẢI cho xem số đang gọi và số đang pha mà không lộ tên khách.

## Success Criteria *(mandatory)*

- **SC-001**: Nhân viên tạo đơn ba món trong không quá 6 thao tác gọi máy chủ.
- **SC-002**: Tin trạng thái tới màn pha chế trong 2 giây khi chạy cục bộ.
- **SC-003**: 100% tình huống chấp nhận có kiểm thử tự động.

## Assumptions

- Thu tiền thật ở 004; kiểm thử của 003 dùng hàm hỗ trợ ghi thanh toán bằng tài khoản sở hữu lược đồ.
- Ưu đãi ở 004 và 005.
