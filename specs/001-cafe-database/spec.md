# Feature Specification: Cơ sở dữ liệu Artisan Cafe

**Feature Branch**: `001-cafe-database`

**Created**: 2026-12-01

**Status**: Draft

**Input**: User description: "Tiếp theo triển khai xây dựng database" cho toàn bộ nghiệp vụ trong tài liệu dự án và canvas.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Bán hàng đúng từ lúc gọi món tới lúc thu tiền (Priority: P1)

Thu ngân và khách tạo đơn tại chỗ hoặc mang đi, quầy pha chế nhận món, thu ngân thu hoặc hoàn tiền.
Hệ thống lưu một nguồn dữ liệu chung và từ chối thao tác sai quy tắc.

**Why this priority**: không có phần này quán không bán được hàng.

**Independent Test**: tạo, pha, thu tiền và hoàn một đơn tại chỗ và một đơn mang đi.

**Acceptance Scenarios**:

1. **Given** bàn 05 và món đang bán, **When** tạo đơn tại chỗ, **Then** đơn lưu bàn, giá và tên món lúc bán.
2. **Given** đơn tại chỗ, **When** không có bàn, **Then** bị từ chối; đơn mang đi không cần bàn và có số gọi.
3. **Given** món tạm hết hoặc ngừng bán, **When** thêm vào đơn, **Then** bị từ chối.
4. **Given** đơn mới, **When** chuyển thẳng sang hoàn thành, **Then** bị từ chối.
5. **Given** đơn rỗng hoặc đã hủy, **When** thu tiền, **Then** bị từ chối.
6. **Given** đơn đã thanh toán, **When** sửa món hoặc xóa đơn, **Then** bị từ chối.
7. **Given** giao dịch đã thu, **When** hoàn vượt số đã thu hoặc không có người duyệt, **Then** bị từ chối.

---

### User Story 2 - Kho khớp với món bán ra (Priority: P2)

Quản lý khai báo công thức, nhập hàng, kiểm kho và hủy hàng. Bán món thì nguyên liệu tự trừ.

**Why this priority**: giá vốn và thất thoát phụ thuộc vào dữ liệu này.

**Independent Test**: nhập hàng, bán một Artisan Latte, kiểm kho và xem tồn, giá vốn.

**Acceptance Scenarios**:

1. **Given** công thức Latte M, **When** bắt đầu pha một ly mang đi, **Then** trừ cà phê, sữa, đường, ly và ống hút đúng một lần.
2. **Given** cùng món tại chỗ, **When** bắt đầu pha, **Then** không trừ ly nhựa và ống hút.
3. **Given** phiếu nhập theo thùng, **When** ghi nhận, **Then** quy đổi sang đơn vị kho và cập nhật giá vốn bình quân.
4. **Given** phiếu kho đã ghi nhận, **When** sửa hoặc xóa, **Then** bị từ chối.
5. **Given** phiếu kiểm được duyệt có chênh lệch, **When** ghi nhận, **Then** tạo biến động kho bằng đúng chênh lệch.

---

### User Story 3 - Nhân viên, ca, công và lương (Priority: P3)

Quản lý xếp ca, duyệt đổi ca, chấm công và chốt bảng lương.

**Why this priority**: nhân sự là chi phí lớn và dữ liệu nhạy cảm.

**Independent Test**: xếp ca một tuần, chấm công và chốt lương một tháng.

**Acceptance Scenarios**:

1. **Given** nhân viên đã có ca, **When** xếp thêm ca chồng giờ, **Then** bị từ chối.
2. **Given** nhân viên đang trong ca, **When** chấm vào lần nữa, **Then** bị từ chối.
3. **Given** phiếu lương, **When** nhập thu nhập và khấu trừ, **Then** thực nhận tự tính, không nhập tay được.
4. **Given** bảng lương đã chốt, **When** sửa phiếu lương, **Then** bị từ chối.

---

### User Story 4 - Két, thu chi và báo cáo (Priority: P4)

Thu ngân mở và chốt ca két; chủ quán xem doanh thu, lãi gộp và công nợ từ dữ liệu gốc.

**Why this priority**: giúp phát hiện lệch tiền và ra quyết định.

**Independent Test**: mở ca, bán tiền mặt, hoàn tiền, chi mua đá, chốt ca và xem doanh thu ngày.

**Acceptance Scenarios**:

1. **Given** ca có tiền đầu ca, bán, hoàn và chi, **When** chốt, **Then** số phải có và chênh lệch được tự tính.
2. **Given** lệch từ ngưỡng cấu hình, **When** chốt không có lý do, **Then** bị từ chối.
3. **Given** ca đã chốt, **When** ghi thêm hoặc sửa, **Then** bị từ chối.
4. **Given** quầy đang có ca mở, **When** mở ca thứ hai, **Then** bị từ chối.

---

### User Story 5 - Khách hàng, điểm và khuyến mãi (Priority: P5)

Khách tích và đổi điểm; chương trình khuyến mãi tuân thủ thời hạn và số lượt.

**Why this priority**: giữ chân khách sau khi bán hàng đã ổn định.

**Independent Test**: hoàn thành một đơn đã trả tiền, đổi điểm, dùng mã tới hết lượt.

**Acceptance Scenarios**:

1. **Given** đơn chỉ hoàn thành hoặc chỉ đã trả, **When** kiểm tra điểm, **Then** chưa cộng; đủ cả hai thì cộng đúng một lần.
2. **Given** khách có 240 điểm, **When** đổi 300 điểm, **Then** bị từ chối.
3. **Given** mã hết hạn, hết lượt hoặc đơn chưa đủ tối thiểu, **When** áp dụng, **Then** bị từ chối.

---

### Edge Cases

- Hai người cùng dùng lượt cuối của một mã: chỉ một lượt thành công.
- Hai đơn mang đi tạo cùng lúc: không trùng số gọi trong ngày.
- Nguyên liệu thiếu khi pha: đơn vẫn chạy, tồn âm được báo để kiểm kho.
- Hủy món đã pha: nguyên liệu không hoàn kho, cần người duyệt và lý do.
- Ca qua nửa đêm; ngày kinh doanh tính theo giờ Việt Nam.
- Đơn giảm còn 0 đồng: được coi là đã thanh toán.
- Đổi giá hoặc tên món: đơn cũ không đổi.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: PHẢI lưu danh mục, món, size, tùy chọn, topping, trạng thái bán và giá VND nguyên.
- **FR-002**: PHẢI lưu khu vực, bàn, đặt bàn, đơn tại chỗ, đơn mang đi và số gọi theo ngày.
- **FR-003**: Đơn và thanh toán PHẢI theo các trạng thái trong constitution; chuyển sai bị từ chối.
- **FR-004**: Món trong đơn PHẢI giữ tên, giá và giá vốn lúc bán; tổng đơn được tính từ món.
- **FR-005**: PHẢI lưu nhiều lần thanh toán cho một đơn, hoàn tiền, người duyệt và lý do.
- **FR-006**: PHẢI hỗ trợ tách đơn và chuyển bàn mà vẫn truy được đơn gốc.
- **FR-007**: PHẢI lưu nguyên liệu, quy đổi đơn vị, lô, hạn dùng, công thức và tự trừ kho.
- **FR-008**: PHẢI lưu nhà cung cấp, nhập, trả nợ, kiểm kho và xuất hủy.
- **FR-009**: PHẢI lưu nhân viên, mức lương theo thời gian, ca, đổi ca, nghỉ phép, chấm công.
- **FR-010**: PHẢI lưu kỳ lương, phiếu lương, tạm ứng; tỷ lệ là cấu hình.
- **FR-011**: PHẢI lưu ca két, sổ thu chi và hóa đơn điện tử cùng trạng thái gửi.
- **FR-012**: PHẢI lưu khách, yêu thích, hạng, sổ điểm, thông báo và khuyến mãi.
- **FR-013**: PHẢI lưu vai trò, quyền và quyền cần PIN; chỉ lưu bản băm của mật khẩu, PIN, OTP.
- **FR-014**: Thao tác nhạy cảm PHẢI ghi nhật ký không sửa được, gồm người làm và giá trị trước, sau.
- **FR-015**: Chứng từ đã chốt PHẢI không sửa, không xóa được; sai thì tạo chứng từ điều chỉnh.
- **FR-016**: PHẢI cung cấp số liệu doanh thu, hiệu quả món, tồn thấp, công nợ và lãi gộp.
- **FR-017**: PHẢI có dữ liệu mẫu tối thiểu 20 món, 8 danh mục, 10 khách, 10 nhân viên, 10 khuyến mãi, 20 đơn.

### Key Entities *(include if feature involves data)*

- **Thực đơn**: danh mục, món, size, nhóm tùy chọn, giá trị tùy chọn.
- **Bán hàng**: bàn, đặt bàn, đơn, món trong đơn, thanh toán, hoàn tiền, hóa đơn điện tử.
- **Khách**: khách, hạng, sổ điểm, phần thưởng, khuyến mãi, lượt dùng, thông báo.
- **Kho**: nguyên liệu, công thức, nhà cung cấp, phiếu kho, biến động kho.
- **Nhân sự**: nhân viên, vai trò, mức lương, ca, chấm công, kỳ lương, phiếu lương.
- **Tài chính và hệ thống**: ca két, thu chi, cài đặt, nhật ký.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% tình huống từ chối nêu trên bị chặn, kể cả khi phần mềm gọi sai.
- **SC-002**: Doanh thu, tồn kho, điểm và số phải có trong két khớp chứng từ gốc, sai số 0.
- **SC-003**: Dựng dữ liệu trống và nạp dữ liệu mẫu trong dưới 2 phút.
- **SC-004**: Mỗi màn trên canvas có nơi lưu cho dữ liệu nghiệp vụ của màn đó.
- **SC-005**: Mọi thay đổi trạng thái đơn, giá, công, két và kho truy được người làm và thời điểm.

## Assumptions

- Một quán duy nhất; chuỗi nhiều chi nhánh nằm ngoài phạm vi.
- Giá bán đã gồm thuế; thuế suất để trống tới khi kế toán xác nhận (TAX_RULES). Chỉ lưu trạng thái
  hóa đơn điện tử, không tích hợp nhà cung cấp.
- Tồn kho trừ khi món bắt đầu pha. Tồn được phép âm do bán hàng và được cảnh báo.
- Một bàn có thể có nhiều đơn mở vì cho phép tách đơn.
- Công thức tính lương, API và giao diện thuộc các tính năng sau.
- Dữ liệu mẫu là hư cấu, số điện thoại không phải của người thật.
