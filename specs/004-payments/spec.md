# Feature Specification: Thanh toán, VNPAY, hoàn tiền và ca két

**Feature Branch**: `004-payments`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Tài liệu dự án mục 9, 12, 22, 33; ROADMAP D01, D07, D08, D10, D12.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Mở ca, thu tiền mặt, chốt ca (Priority: P1)

**Why this priority**: quán luôn cần tiền mặt và đối chiếu.

**Independent Test**: lặp lại số trên canvas CloseShift.

**Acceptance Scenarios**:

1. **Given** chưa có ca, **When** thu tiền mặt, **Then** 409 `CASH_SHIFT_CLOSED`.
2. **Given** ca mở với 1.000.000đ, bán tiền mặt 1.480.000đ, hoàn 55.000đ, chi 120.000đ, **When** chốt với 2.290.000đ và có lý do, **Then** phải có 2.305.000đ, lệch -15.000đ.
3. **Given** lệch từ 10.000đ và không lý do, **When** chốt, **Then** 409 `CASH_REASON_REQUIRED`.
4. **Given** còn đơn tại chỗ chưa thanh toán, **When** chốt, **Then** cảnh báo danh sách nhưng vẫn chốt được.
5. **Given** người mở ca, **When** tự duyệt lệch mà không có `CASH_APPROVE`, **Then** 403.
6. **Given** khách đưa 200.000đ cho đơn 189.800đ, **When** thu, **Then** thối 10.200đ.

---

### User Story 2 - Thanh toán VNPAY sandbox (Priority: P1)

**Why this priority**: kênh trả trước của đơn web và mang đi.

**Independent Test**: tạo giao dịch, giả lập IPN hợp lệ, sai chữ ký, sai tiền, lặp, đến muộn.

**Acceptance Scenarios**:

1. **Given** đơn chưa trả, **When** tạo giao dịch, **Then** trả URL có chữ ký, đơn `PENDING`, hạn 15 phút.
2. **Given** IPN đúng và mã `00`, **When** nhận, **Then** đơn `PAID`, trả `RspCode` `00`.
3. **Given** IPN lặp, **When** nhận, **Then** `RspCode` `02`, không cộng hai lần.
4. **Given** chữ ký sai, **When** nhận, **Then** `97`, dữ liệu không đổi, có bản ghi thông báo.
5. **Given** số tiền lệch, **When** nhận, **Then** `04`.
6. **Given** không có mã giao dịch, **When** nhận, **Then** `01`.
7. **Given** chỉ có trang trả về, **When** mở, **Then** máy chủ kiểm tra chữ ký và gọi tra cứu trước khi ghi nhận.
8. **Given** quá hạn, **When** tác vụ chạy, **Then** tra cứu rồi mới đánh dấu thất bại.
9. **Given** thành công đến muộn, đơn chưa thu cách khác, **When** nhận, **Then** ghi nhận `PAID`.
10. **Given** thành công đến muộn, đơn đã hủy hoặc đã thu, **When** nhận, **Then** `NEEDS_REVIEW` và hiện trong danh sách cần xử lý.
11. **Given** chưa cấu hình khóa, **When** tạo giao dịch, **Then** 409 `VNPAY_NOT_CONFIGURED`.

---

### User Story 3 - Nhiều hình thức, giảm giá tay (Priority: P2)

**Acceptance Scenarios**:

1. **Given** đơn 189.800đ, **When** thu 100.000đ tiền mặt và 89.800đ thẻ, **Then** `PAID`.
2. **Given** đơn chia 3 người, **When** chia đều, **Then** tổng các phần bằng tổng đơn, phần dư vào phần đầu.
3. **Given** thu ngân, **When** giảm tay không có duyệt, **Then** 403.
4. **Given** đang chờ VNPAY, **When** muốn trả tiền mặt, **Then** hủy giao dịch chờ sau khi tra cứu không thành công.

**Why this priority**: thường gặp tại quầy. **Independent Test**: một đơn trả hai hình thức.

---

### User Story 4 - Hoàn tiền và hóa đơn (Priority: P2)

**Acceptance Scenarios**:

1. **Given** giao dịch tiền mặt, **When** hoàn một món có duyệt, **Then** trừ két ca hiện tại, đơn vẫn `PAID`.
2. **Given** giao dịch VNPAY, **When** hoàn, **Then** gọi API hoàn; chỉ ghi phiếu hoàn khi cổng chấp nhận.
3. **Given** cổng chấp nhận nhưng ghi phiếu lỗi, **When** xử lý, **Then** `NEEDS_REVIEW`, không gọi hoàn lần hai.
4. **Given** hai yêu cầu hoàn song song, **When** xử lý, **Then** không vượt số đã thu.
5. **Given** đơn bất kỳ, **When** xem hóa đơn, **Then** đủ món, giảm, tổng, thanh toán, hoàn để in từ trình duyệt.

**Why this priority**: cần nhưng ít xảy ra. **Independent Test**: hoàn một phần và toàn bộ.

### Edge Cases

- IPN tới trước khi transaction tạo giao dịch commit: trả `99` để cổng gọi lại.
- Máy chủ tắt giữa lúc gọi hoàn: thông báo `REFUND` chưa kết quả phải chặn gọi lại tự động.
- Trang trả về bị mở nhiều lần; người dùng đóng trang.

## Requirements *(mandatory)*

- **FR-001**: PHẢI lưu mọi thông báo của cổng, kể cả sai chữ ký, vào `payment_gateway_events`.
- **FR-002**: PHẢI so chữ ký bằng phép so thời gian cố định; không ghi khóa vào log.
- **FR-003**: PHẢI tách lớp `PaymentGateway` khỏi VNPAY.
- **FR-004**: PHẢI gọi HTTP ngoài transaction database, có thời hạn 10 giây.
- **FR-005**: PHẢI chỉ cho người có `CASH_SHIFT` mở và chốt ca; duyệt lệch cần `CASH_APPROVE`.

## Success Criteria *(mandatory)*

- **SC-001**: Gửi một IPN 10 lần song song chỉ ghi nhận một lần.
- **SC-002**: Tổng tiền đơn bằng tổng thu trừ hoàn ở mọi kiểm thử.
- **SC-003**: 100% tình huống chấp nhận có kiểm thử; VNPAY thật kiểm tra tay một lần khi có khóa.

## Assumptions

- Thẻ và ví tại quầy chỉ ghi nhận tay. Không in trực tiếp ra máy in.
