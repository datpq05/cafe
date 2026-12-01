# Feature Specification: Kho hàng và nhà cung cấp

**Feature Branch**: `007-inventory`

**Created**: 2026-12-01

**Status**: Approved

**Input**: Tài liệu dự án mục 29; canvas Stock, Receipt, Stocktake, Waste, Suppliers.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Nguyên liệu và tồn kho (Priority: P1)

**Why this priority**: nền của mọi phiếu.

**Independent Test**: xem tồn, lọc sắp hết và gần hết hạn.

**Acceptance Scenarios**:

1. **Given** tồn dưới tối thiểu, gần hạn, âm, **When** xem, **Then** đúng trạng thái `LOW`, `EXPIRING`, `NEGATIVE`.
2. **Given** tạo nguyên liệu có tồn đầu, **When** lưu, **Then** từ chối; phải dùng phiếu.
3. **Given** đổi đơn vị kho khi đã có biến động, **When** lưu, **Then** 409.
4. **Given** nguyên liệu, **When** xem lịch sử, **Then** tổng biến động bằng tồn.

---

### User Story 2 - Nhập hàng và công nợ (Priority: P1)

**Acceptance Scenarios**:

1. **Given** phiếu nháp 4 thùng sữa 12 lít giá 408.000đ, **When** ghi, **Then** tồn tăng 48 lít, giá trị tăng 1.632.000đ.
2. **Given** ghi và trả ngay một phần, **When** lưu, **Then** có phiếu chi và công nợ còn lại trong cùng giao dịch.
3. **Given** phiếu đã ghi, **When** sửa, **Then** 409 `STOCK_DOC_LOCKED`.
4. **Given** trả hàng, **When** ghi, **Then** tồn và công nợ giảm.
5. **Given** gợi ý nhập, **When** xem, **Then** số lượng = mức dùng 7 ngày + tối thiểu − tồn, làm tròn lên đơn vị nhập, không âm.

**Why this priority**: nguồn giá vốn. **Independent Test**: nhập, trả một phần, trả nốt.

---

### User Story 3 - Kiểm kho, hủy, điều chỉnh (Priority: P2)

**Acceptance Scenarios**:

1. **Given** kiểm lệch, **When** duyệt không có nguyên nhân, **Then** 409.
2. **Given** người lập phiếu không có `STOCK_APPROVE`, **When** tự duyệt, **Then** 403.
3. **Given** bán thêm sau khi đếm, **When** ghi phiếu, **Then** chỉ ghi chênh lệch lúc đếm.
4. **Given** hủy hàng, **When** ghi, **Then** tồn giảm theo giá vốn.
5. **Given** hao hụt vượt định mức, **When** xem báo cáo, **Then** có cảnh báo.

**Why this priority**: kiểm soát thất thoát. **Independent Test**: lặp lại số trên canvas Stocktake.

### Edge Cases

- Một nguyên liệu xuất hiện hai dòng trong phiếu kiểm: từ chối. Đếm nhầm phải xóa dòng và thêm lại để lấy lại tồn hệ thống.

## Requirements *(mandatory)*

- **FR-001**: PHẢI chỉ đổi tồn qua phiếu và bán hàng.
- **FR-002**: PHẢI dùng số thập phân cho lượng, số nguyên cho tiền.
- **FR-003**: PHẢI ghi phiếu thành công hoặc không gì cả, kể cả phiếu chi đi kèm.
- **FR-004**: PHẢI báo realtime nội bộ khi nguyên liệu xuống dưới tối thiểu.

## Success Criteria *(mandatory)*

- **SC-001**: Tồn và giá trị luôn bằng tổng sổ.
- **SC-002**: Công nợ bằng nhập trừ trả hàng trừ đã trả.

## Assumptions

- Một kho; không theo dõi xuất theo lô. Người lập phiếu được phép tự duyệt nếu có `STOCK_APPROVE`.
