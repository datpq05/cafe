# Feature Specification: Tính lương

**Feature Branch**: `009-payroll`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Canvas Payroll, Payslip; ROADMAP D11, D15, D18.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Lập và tính bảng lương (Priority: P1)

**Why this priority**: lõi của tính năng.

**Independent Test**: dữ liệu mẫu cho kết quả trùng bảng trên canvas.

**Acceptance Scenarios**:

1. **Given** Lê Quốc Huy 10.400.000đ, 26 công, tăng ca 8 giờ, phụ cấp 500.000đ, thiếu 1 giờ, bảo hiểm 10,5%, tạm ứng 2.000.000đ, **When** tính, **Then** thực nhận 8.358.000đ.
2. **Given** Phạm Thu Hà 8.320.000đ, 25/26 công, tăng ca 4 giờ, phụ cấp 500.000đ, thiếu 2,5 giờ, bảo hiểm 10,5%, **When** tính, **Then** 7.766.400đ.
3. **Given** Võ Gia Khánh 26.000đ/giờ, 104 giờ, phụ cấp 200.000đ, thiếu 2 giờ, **When** tính, **Then** 2.852.000đ.
4. **Given** còn công chưa duyệt trong tháng, **When** tính, **Then** cảnh báo danh sách; chốt thì 409 `ATTENDANCE_PENDING`.
5. **Given** chưa nhập tỷ lệ bảo hiểm và có người đóng, **When** tính, **Then** 409 `SETTING_MISSING`.
6. **Given** khấu trừ lớn hơn thu nhập, **When** tính, **Then** báo người đó, không lưu số âm.
7. **Given** đổi mức lương giữa tháng, **When** tính, **Then** mỗi ngày công dùng mức của ngày đó.

---

### User Story 2 - Chốt, trả và phiếu lương (Priority: P1)

**Acceptance Scenarios**:

1. **Given** chủ quán, **When** chốt, **Then** khóa; quản lý thì 403.
2. **Given** đã chốt, **When** trả, **Then** mỗi người một phiếu chi bằng thực nhận, kỳ thành `PAID`, tất cả hoặc không.
3. **Given** nhân viên, **When** xem phiếu của mình, **Then** thấy chi tiết và xác nhận được; phiếu người khác 404.
4. **Given** chốt, **When** xuất Excel, **Then** cột và tổng khớp màn hình.

**Why this priority**: kết thúc chu kỳ. **Independent Test**: chốt và trả một kỳ.

---

### User Story 3 - Tạm ứng (Priority: P2)

**Acceptance Scenarios**:

1. **Given** nhân viên xin tạm ứng, **When** chủ quán chi, **Then** có phiếu chi `ADVANCE` và tự trừ kỳ lương.
2. **Given** phiếu tạm ứng bị đảo, **When** tính, **Then** không trừ.

**Why this priority**: bổ trợ. **Independent Test**: tạm ứng rồi tính lương.

### Edge Cases

- Nghỉ việc giữa tháng; không có công; làm ngoài ca chưa được duyệt; tháng không có mức lương hiệu lực.

## Requirements *(mandatory)*

- **FR-001**: PHẢI tính bằng lớp thuần, số thập phân chính xác, làm tròn nửa lên ở từng khoản về VND.
- **FR-002**: PHẢI tính lại được khi còn nháp, giữ thưởng và thuế nhập tay.
- **FR-003**: KHÔNG ĐƯỢC có khoản phạt tiền.
- **FR-004**: PHẢI lưu đủ dữ liệu để giải thích từng khoản.

## Success Criteria *(mandatory)*

- **SC-001**: Tổng bảng mẫu thực trả 42.438.400đ.
- **SC-002**: Tổng phiếu chi lương bằng tổng thực nhận.

## Assumptions

- Thuế thu nhập cá nhân nhập tay. Yêu cầu tạm ứng trao đổi ngoài hệ thống; hệ thống chỉ ghi phiếu chi.
