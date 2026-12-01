# Feature Specification: Thu chi, báo cáo, hóa đơn điện tử, cài đặt, nhật ký

**Feature Branch**: `010-finance-reports`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Tài liệu dự án mục 24, 34, 35, 36; canvas nhóm 6 và Dashboard; ROADMAP D11, D14, D15.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Tổng quan và báo cáo doanh thu (Priority: P1)

**Why this priority**: chủ quán cần số liệu để quyết định.

**Independent Test**: tạo đơn mẫu, so báo cáo với chứng từ gốc.

**Acceptance Scenarios**:

1. **Given** quản lý, **When** mở tổng quan, **Then** thấy số trong ngày, đơn theo giờ, món chạy, việc cần xử lý.
2. **Given** khoảng ngày, **When** xem doanh thu, **Then** gộp theo ngày, danh mục, kênh, hình thức, nhân viên; tổng các nhóm bằng nhau.
3. **Given** đơn hoàn một phần, **When** xem, **Then** doanh thu thuần đã trừ.
4. **Given** ngày không có đơn, **When** xem, **Then** vẫn có dòng 0.
5. **Given** báo cáo, **When** xuất Excel, **Then** khớp màn hình.
6. **Given** quản lý không có `REPORT_VIEW`, **When** mở doanh thu chi tiết, **Then** 403.
7. **Given** hiệu quả món, **When** xem, **Then** phân bốn nhóm theo trung vị số bán và tỷ lệ lãi của kỳ.

---

### User Story 2 - Thu chi và lãi lỗ (Priority: P1)

**Acceptance Scenarios**:

1. **Given** phiếu chi sai, **When** sửa, **Then** không được; đảo phiếu thì được một lần.
2. **Given** lương và nhập hàng, **When** xem lãi lỗ, **Then** không tính hai lần.
3. **Given** kỳ lương chưa chốt, **When** xem lãi lỗ tháng, **Then** ghi chú thiếu lương.
4. **Given** chi từ két, **When** không có ca mở, **Then** 409.

**Why this priority**: kết quả kinh doanh. **Independent Test**: lãi lỗ trùng phép cộng tay.

---

### User Story 3 - Hóa đơn điện tử mô phỏng (Priority: P3)

**Acceptance Scenarios**:

1. **Given** đơn đã trả, **When** yêu cầu hóa đơn, **Then** `PENDING` rồi tác vụ chuyển `ISSUED` có số mô phỏng.
2. **Given** mã số thuế không phải 10 hoặc 13 số, **When** phát hành, **Then** `ERROR`; sửa rồi gửi lại được.
3. **Given** đã phát hành, **When** sửa, **Then** 409; lập điều chỉnh được.
4. **Given** mọi chỗ hiển thị, **When** xem, **Then** có chữ "Mô phỏng".

**Why this priority**: minh họa. **Independent Test**: một hóa đơn lỗi rồi gửi lại.

---

### User Story 4 - Cài đặt và nhật ký (Priority: P2)

**Acceptance Scenarios**:

1. **Given** chủ quán, **When** đổi cài đặt sai kiểu hoặc ngoài khoảng, **Then** 400.
2. **Given** khóa lạ, **When** ghi, **Then** 400; không tạo khóa mới.
3. **Given** nhật ký, **When** lọc theo người, phân hệ, ngày, **Then** đúng; không thấy lương nếu thiếu quyền.

**Why this priority**: vận hành. **Independent Test**: đổi một cài đặt rồi xem nhật ký.

### Edge Cases

- Khoảng ngày quá 366 ngày: 400. Múi giờ biên ngày. Phiếu đảo của phiếu đảo: từ chối.

## Requirements *(mandatory)*

- **FR-001**: PHẢI đọc báo cáo từ view hoặc truy vấn trên chứng từ gốc, không cộng ở máy khách.
- **FR-002**: PHẢI khai báo kiểu và khoảng cho từng khóa cài đặt ở một chỗ.
- **FR-003**: Tổng quan cho quản lý chỉ gồm số trong ngày, không gồm lãi lỗ.

## Success Criteria *(mandatory)*

- **SC-001**: Doanh thu thuần bằng tiền thu trừ hoàn, sai số 0.
- **SC-002**: Báo cáo 12 tháng trả về dưới 3 giây với dữ liệu mẫu.

## Assumptions

- Xuất PDF bằng chức năng in của trình duyệt.
