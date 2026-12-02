# Feature Specification: Thanh toán MoMo song song VNPAY

**Feature Branch**: `015-momo-payments`

**Created**: 2026-12-02

**Status**: Draft

**Input**: User description: "Tích hợp cổng thanh toán MoMo sandbox song song với VNPAY đã có (specs/004-payments). Khách (web, đơn trả trước) và thu ngân (POS) chọn VNPAY hoặc MoMo ngay trên màn thanh toán; chỉ hiện cổng đã cấu hình khóa. Mỗi giao dịch luôn tra cứu, hoàn tiền, nhận IPN qua đúng cổng đã tạo ra nó. Giữ nguyên các bảo đảm của 004 cho MoMo."

**Phụ thuộc**: `004-payments` (luồng ghi nhận cổng, hoàn tiền, ca két), `012-fe-customer`, `013-fe-pos`.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Khách trả đơn web bằng MoMo (Priority: P1)

Khách đặt đơn trên web, tới màn thanh toán thấy các cổng đang dùng được (VNPAY, MoMo). Khách chọn MoMo,
được chuyển sang trang MoMo, quét mã hoặc mở ứng dụng MoMo để trả, rồi quay lại trang kết quả của quán.
Đơn chỉ chuyển sang đã trả khi quán nhận được xác nhận hợp lệ từ MoMo.

**Why this priority**: là lý do có tính năng: thêm kênh trả trước phổ biến cho đơn web và mang đi, đồng thời
có cổng dự phòng khi VNPAY không truy cập được.

**Independent Test**: với khóa sandbox MoMo, tạo đơn web, chọn MoMo, trả bằng ví thử; giả lập thông báo hợp lệ,
sai chữ ký, sai tiền, lặp, đến muộn và kiểm tra trạng thái đơn.

**Acceptance Scenarios**:

1. **Given** đơn chưa trả và cả hai cổng đã cấu hình, **When** khách mở màn thanh toán, **Then** thấy hai lựa chọn VNPAY và MoMo, cổng đầu danh sách được chọn sẵn và khách đổi được trước khi bấm trả.
2. **Given** chỉ MoMo được cấu hình, **When** khách mở màn thanh toán, **Then** chỉ thấy MoMo; không cổng nào được cấu hình thì thấy thông báo "Chưa hỗ trợ thanh toán trực tuyến" và không có nút trả.
3. **Given** đơn chưa trả, **When** khách chọn MoMo, **Then** nhận liên kết thanh toán MoMo cho toàn bộ số còn thiếu, giao dịch ở trạng thái `PENDING`, hạn 15 phút, ghi rõ cổng là MoMo.
4. **Given** giao dịch MoMo đang chờ, **When** MoMo báo thành công hợp lệ, **Then** giao dịch và đơn `PAID`, tiền ghi nhận bằng đúng số đã tạo.
5. **Given** MoMo báo thành công hai lần hoặc 10 lần cùng lúc, **When** xử lý, **Then** chỉ ghi nhận một lần, các lần sau được ghi là lặp.
6. **Given** thông báo có chữ ký sai, **When** nhận, **Then** không đổi dữ liệu đơn và giao dịch, vẫn lưu bản ghi thông báo bị từ chối.
7. **Given** thông báo có số tiền khác số đã tạo, **When** nhận, **Then** từ chối, không đổi trạng thái, lưu bản ghi bị từ chối.
8. **Given** thông báo có mã giao dịch không tồn tại, **When** nhận, **Then** từ chối và lưu bản ghi.
9. **Given** khách quay về trang kết quả, **When** trang mở, **Then** máy chủ kiểm tra chữ ký và tra cứu MoMo trước khi ghi nhận; trang hiện đúng tên cổng MoMo trong mọi thông báo.
10. **Given** khách hủy trên trang MoMo hoặc trả thất bại, **When** quay về, **Then** giao dịch `FAILED`, đơn vẫn chưa trả, khách được mời thử lại và chọn lại cổng.

---

### User Story 2 - Thu ngân thu tiền qua MoMo tại quầy (Priority: P1)

Thu ngân mở màn thu tiền của đơn, chọn hình thức MoMo, hệ thống tạo mã để khách quét bằng điện thoại.
Màn hình tự cập nhật khi khách trả xong. Thu ngân có thể hủy chờ để đổi sang hình thức khác.

**Why this priority**: quầy là nơi thu tiền nhiều nhất; ví MoMo là cách trả quen thuộc của khách tại quầy.

**Independent Test**: trên POS, tạo mã MoMo cho một đơn, giả lập thanh toán thành công, kiểm tra màn tự chuyển
sang đã trả; tạo mã khác rồi hủy chờ và thu tiền mặt.

**Acceptance Scenarios**:

1. **Given** người dùng có quyền `ORDER_PAYMENT` và MoMo đã cấu hình, **When** mở màn thu tiền, **Then** thấy lựa chọn "MoMo QR" bên cạnh tiền mặt và VNPAY QR (nếu VNPAY cũng đã cấu hình).
2. **Given** người dùng không có `ORDER_PAYMENT`, **When** gọi tạo giao dịch MoMo, **Then** máy chủ từ chối 403.
3. **Given** đơn còn thiếu 189.800đ, **When** thu ngân tạo mã MoMo, **Then** mã và liên kết cho đúng 189.800đ, mã giao dịch hiển thị trên màn.
4. **Given** đơn còn thiếu 189.800đ, **When** thu ngân nhập 89.800đ cho MoMo sau khi đã thu 100.000đ tiền mặt, **Then** chỉ tạo mã cho 89.800đ, đơn `PAID` khi MoMo xác nhận.
5. **Given** đang chờ MoMo, **When** khách trả xong, **Then** màn thu tiền tự chuyển sang đã trả trong vòng vài giây, không cần tải lại.
6. **Given** đang chờ MoMo, **When** thu ngân hủy chờ, **Then** hệ thống tra cứu MoMo trước; chỉ hủy khi MoMo xác nhận chưa trả, rồi cho phép thu cách khác.
7. **Given** đang chờ MoMo, **When** tra cứu cho thấy khách vừa trả xong, **Then** không hủy mà ghi nhận `PAID` và báo cho thu ngân.
8. **Given** đơn đã `CANCELLED`, **When** tạo giao dịch MoMo, **Then** bị từ chối.

---

### User Story 3 - Giao dịch quá hạn và thành công đến muộn (Priority: P1)

Giao dịch MoMo không có kết quả sau hạn phải được dọn dẹp, nhưng không được đánh thất bại khi khách thực ra
đã trả.

**Why this priority**: sai ở đây làm quán mất tiền hoặc thu hai lần.

**Independent Test**: tạo giao dịch MoMo, để quá hạn với cổng giả trả các kết quả khác nhau; gửi thông báo thành
công sau khi đơn đã hủy hoặc đã thu cách khác.

**Acceptance Scenarios**:

1. **Given** giao dịch MoMo quá hạn, **When** tác vụ quét chạy, **Then** tra cứu MoMo trước; MoMo báo chưa trả thì `FAILED`, báo đã trả thì `PAID`.
2. **Given** tra cứu MoMo lỗi hoặc quá 10 giây, **When** tác vụ quét chạy, **Then** giữ nguyên `PENDING` và thử lại ở lần quét sau.
3. **Given** thành công đến muộn và đơn chưa thu bằng cách khác, **When** nhận, **Then** ghi nhận `PAID`.
4. **Given** thành công đến muộn và đơn đã hủy hoặc đã thu đủ, **When** nhận, **Then** ghi `NEEDS_REVIEW` và hiện trong danh sách cần xử lý, ghi rõ cổng MoMo.
5. **Given** thông báo MoMo tới trước khi giao dịch được lưu xong, **When** nhận, **Then** trả lỗi tạm để MoMo gửi lại, không mất thông báo.

---

### User Story 4 - Hoàn tiền giao dịch MoMo (Priority: P2)

Quản lý hoàn một phần hoặc toàn bộ tiền cho giao dịch đã trả qua MoMo. Tiền được hoàn qua đúng MoMo.

**Why this priority**: cần nhưng ít xảy ra; dùng chung quy trình duyệt hoàn tiền của 004.

**Independent Test**: với cổng giả, hoàn một phần và toàn bộ giao dịch MoMo; gửi hai yêu cầu hoàn song song.

**Acceptance Scenarios**:

1. **Given** giao dịch MoMo đã trả, **When** hoàn có duyệt quản lý, **Then** gửi yêu cầu hoàn tới MoMo; chỉ ghi phiếu hoàn khi MoMo chấp nhận.
2. **Given** MoMo từ chối yêu cầu hoàn, **When** xử lý, **Then** không ghi phiếu hoàn, báo lỗi rõ lý do cho người dùng.
3. **Given** MoMo chấp nhận nhưng ghi phiếu lỗi, **When** xử lý, **Then** `NEEDS_REVIEW`, không gửi yêu cầu hoàn lần hai.
4. **Given** hai yêu cầu hoàn song song, **When** xử lý, **Then** tổng hoàn không vượt số đã thu qua giao dịch đó.
5. **Given** thu ngân không có duyệt quản lý, **When** hoàn, **Then** bị từ chối.
6. **Given** giao dịch VNPAY đã trả, **When** hoàn, **Then** vẫn hoàn qua VNPAY như 004, không bị ảnh hưởng bởi MoMo.

---

### User Story 5 - Mỗi giao dịch luôn đi đúng cổng của nó (Priority: P2)

Khi hai cổng cùng chạy, mọi thao tác sau khi tạo (nhận thông báo, tra cứu, hủy, hoàn, quét quá hạn) đều đi
qua đúng cổng đã tạo giao dịch, kể cả khi sau đó cấu hình cổng bị tắt.

**Why this priority**: bảo đảm thêm MoMo không làm hỏng luồng VNPAY đang chạy.

**Independent Test**: tạo một giao dịch VNPAY và một giao dịch MoMo cho hai đơn, chạy tra cứu, quét quá hạn,
hoàn tiền; kiểm tra mỗi giao dịch chỉ chạm tới cổng của nó.

**Acceptance Scenarios**:

1. **Given** một giao dịch VNPAY và một giao dịch MoMo cùng chờ, **When** tác vụ quét chạy, **Then** mỗi giao dịch được tra cứu qua đúng cổng của nó.
2. **Given** thông báo có định dạng MoMo nhưng mã giao dịch thuộc VNPAY, **When** nhận, **Then** từ chối và lưu bản ghi.
3. **Given** đơn đang có giao dịch VNPAY chờ, **When** khách hoặc thu ngân chọn MoMo, **Then** giao dịch VNPAY chờ được tra cứu và hủy trước (như 004 US3.4); nếu VNPAY báo đã trả thì không tạo giao dịch MoMo.
4. **Given** giao dịch MoMo đang chờ và quản trị gỡ khóa MoMo, **When** có thông báo hoặc tới hạn quét, **Then** giao dịch vẫn được xử lý nếu đủ thông tin kiểm tra chữ ký; nếu không, giữ `PENDING` và hiện trong danh sách cần xử lý.
5. **Given** MoMo chưa cấu hình, **When** gọi tạo giao dịch MoMo, **Then** 409 báo cổng chưa cấu hình; VNPAY vẫn hoạt động bình thường.
6. **Given** bộ kiểm thử của 004 cho VNPAY, **When** chạy lại sau thay đổi, **Then** tất cả vẫn đạt.

### Edge Cases

- Khách mở trang trả về nhiều lần, hoặc đóng trang trước khi quay về: kết quả chỉ ghi nhận một lần, dựa vào thông báo hoặc tra cứu.
- Số tiền nhỏ hơn mức tối thiểu hoặc lớn hơn mức tối đa MoMo nhận: từ chối trước khi gọi MoMo, báo rõ cho người dùng và gợi ý cổng hoặc hình thức khác.
- MoMo không phản hồi khi tạo giao dịch: không để lại giao dịch `PENDING` treo không có liên kết; báo lỗi để người dùng thử lại hoặc chọn cổng khác.
- Máy chủ tắt giữa lúc gửi yêu cầu hoàn: yêu cầu hoàn chưa có kết quả phải chặn gửi lại tự động.
- Hai thiết bị cùng bấm tạo giao dịch cho một đơn: chỉ một giao dịch cổng được chờ tại một thời điểm.
- Nội dung đơn có tiếng Việt có dấu: chữ ký vẫn khớp, nội dung hiển thị trên MoMo đọc được.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Hệ thống PHẢI hỗ trợ đồng thời hai cổng VNPAY và MoMo; mỗi cổng bật khi và chỉ khi đã có đủ khóa cấu hình.
- **FR-002**: Hệ thống PHẢI cung cấp danh sách cổng đang dùng được cho web khách và POS; giao diện chỉ hiện các cổng trong danh sách đó.
- **FR-003**: Mỗi giao dịch cổng PHẢI lưu cổng đã tạo ra nó; mọi thông báo, tra cứu, hủy, hoàn và quét quá hạn PHẢI đi qua đúng cổng đó.
- **FR-004**: PHẢI lưu mọi thông báo của MoMo, kể cả sai chữ ký, sai tiền, lặp, không tìm thấy, cùng chỗ lưu với thông báo VNPAY và ghi rõ cổng.
- **FR-005**: PHẢI kiểm tra chữ ký MoMo bằng phép so thời gian cố định; khóa bí mật KHÔNG ĐƯỢC xuất hiện trong mã nguồn, log hay phản hồi.
- **FR-006**: Thông báo thành công của MoMo PHẢI được ghi nhận đúng một lần, kể cả khi tới nhiều lần hoặc song song.
- **FR-007**: Số tiền là số nguyên VND; số tiền trong thông báo hoặc tra cứu khác số đã tạo PHẢI bị từ chối.
- **FR-008**: Trang trả về PHẢI kiểm tra chữ ký và tra cứu MoMo trước khi ghi nhận; không tin tham số trên đường dẫn.
- **FR-009**: Tác vụ quét quá hạn PHẢI tra cứu MoMo trước khi đánh `FAILED`.
- **FR-010**: Thành công đến muộn cho đơn đã hủy hoặc đã thu đủ PHẢI vào `NEEDS_REVIEW` và hiện trong danh sách cần xử lý với tên cổng.
- **FR-011**: Hoàn tiền giao dịch MoMo PHẢI dùng quy trình duyệt của 004 và chỉ ghi phiếu hoàn khi MoMo chấp nhận.
- **FR-012**: Mọi lời gọi tới MoMo PHẢI nằm ngoài giao dịch dữ liệu và có thời hạn 10 giây.
- **FR-013**: Một đơn chỉ có tối đa một giao dịch cổng đang chờ ở mọi thời điểm, bất kể cổng nào.
- **FR-014**: Tạo giao dịch MoMo khi chưa cấu hình PHẢI trả 409 với mã lỗi riêng; tạo giao dịch khi đơn đã hủy PHẢI bị từ chối.
- **FR-015**: Thu tiền qua MoMo tại quầy cần quyền `ORDER_PAYMENT`; hoàn tiền cần duyệt quản lý như 004. Máy chủ PHẢI kiểm tra quyền.
- **FR-016**: Màn thanh toán web, POS, trang kết quả và theo dõi đơn PHẢI hiện đúng tên cổng của giao dịch, bằng tiếng Việt, có trạng thái đang tải, lỗi và thành công.
- **FR-017**: Hành vi VNPAY của 004 PHẢI giữ nguyên; bộ kiểm thử 004 PHẢI tiếp tục đạt.

### Key Entities

- **Cổng thanh toán**: VNPAY hoặc MoMo; có trạng thái đã cấu hình hay chưa, giới hạn số tiền tối thiểu và tối đa.
- **Giao dịch cổng** (mở rộng từ 004): thuộc một đơn, có cổng, mã gửi cổng duy nhất, số tiền, trạng thái, hạn, mã tham chiếu phía cổng.
- **Thông báo cổng** (mở rộng từ 004): mỗi lần cổng báo kết quả, trả về hoặc tra cứu; có cổng, loại, kết quả xử lý (đã áp dụng, lặp, từ chối, cần xử lý) và nội dung gốc.
- **Phiếu hoàn** (từ 004): gắn với giao dịch; hoàn qua cổng của giao dịch đó.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Gửi một thông báo thành công MoMo 10 lần song song chỉ ghi nhận một lần.
- **SC-002**: Ở mọi kiểm thử, tổng tiền đơn bằng tổng thu trừ hoàn, bất kể trả bằng một hay nhiều cổng và hình thức.
- **SC-003**: 100% tình huống chấp nhận có kiểm thử tự động với cổng giả; luồng MoMo sandbox thật được kiểm tra tay một lần từ tạo giao dịch tới đơn đã trả.
- **SC-004**: Tại quầy, từ lúc khách trả xong trên ví tới lúc màn thu tiền hiện đã trả không quá 5 giây khi thông báo tới bình thường.
- **SC-005**: Khách hoàn tất trả bằng MoMo trên điện thoại trong không quá 3 bước kể từ màn thanh toán của quán (chọn MoMo, trả trên MoMo, xem kết quả).
- **SC-006**: Toàn bộ kiểm thử VNPAY của 004 đạt sau khi thêm MoMo.

## Assumptions

- Dùng môi trường thử (sandbox) của MoMo; chuyển sang môi trường thật chỉ đổi cấu hình, không đổi mã.
- Hình thức MoMo là trả qua ví (quét mã hoặc mở ứng dụng); thẻ ngân hàng qua MoMo nằm ngoài phạm vi.
- Giới hạn số tiền tối thiểu, tối đa và thời hạn giao dịch của từng cổng là cấu hình, mặc định theo tài liệu MoMo.
- Thứ tự hiện cổng mặc định: VNPAY trước, MoMo sau; không lưu cổng khách đã chọn lần trước.
- Thông báo kết quả từ MoMo chỉ tới được khi máy chủ có địa chỉ công khai; khi chạy local, nhóm dùng đường hầm hoặc dựa vào trang trả về và tác vụ quét.
- Máy chủ thử của MoMo chặn một số chương trình gọi tự động theo nhận dạng; máy chủ quán phải tự xưng tên ứng dụng riêng khi gọi.
- Ví và thẻ thu tay tại quầy (CARD, EWALLET của 004) giữ nguyên, không liên quan tới cổng MoMo trực tuyến.
- Quyền dùng lại từ 004 (`ORDER_PAYMENT`, duyệt quản lý khi hoàn), không thêm quyền mới.
