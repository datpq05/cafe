# Tasks: 017-canvas-gaps — lấp phần FE/BE còn thiếu so với canvas

Nguồn: canvas `docs/canvas/*.dc.html` (đã dựng giao diện ở 016-fe-canvas). Đối chiếu ngày 02/12/2026:
77/216 endpoint BE chưa được FE gọi; một số khối canvas chưa có API.

## Đợt A1 — FE nối API đã có (song song, mỗi task một vùng file)

- [X] F1 POS: gắn/tạo khách, đổi điểm, mã ưu đãi, voucher, khuyến mãi khả dụng; thêm/sửa/hủy món trên đơn đã tạo; bắt đầu pha từng món
  — `services/pos.service.ts`, `types/pos.ts`, `pages/pos/{PosMainPage,PosPayPage,PosOrdersPage,KitchenPage}.tsx`
- [X] F2 Admin nhân sự: sửa nhân viên, đặt lại mật khẩu, mức lương, tạm ứng, chép tuần, duyệt đổi ca/nghỉ phép, sửa công, tăng ca, mẫu ca, sửa phiếu lương
  — `services/admin/hr.service.ts`, `types/admin-hr.ts`, `pages/admin/AdminHrPages.tsx`
- [X] F3 Nhân viên tự phục vụ + khách: đổi mật khẩu/PIN, phản hồi đổi ca; chi tiết đơn của khách
  — `services/me.service.ts`, `services/customer.service.ts`, `pages/pos/MyShiftPage.tsx`, `pages/customer/OrderHistoryPage.tsx`
- [X] F4 Admin thực đơn: nhân bản món, bật/tắt bán, tải ảnh, sửa/sắp danh mục, sửa nhóm tùy chọn, giá trị tùy chọn và công thức của chúng
  — `services/admin/catalog.service.ts`, `types/admin-catalog.ts`, `pages/admin/AdminCatalogPages.tsx`
- [X] F5 Admin kho: chi tiết/sửa nguyên liệu, lịch sử nhập xuất, đơn vị nhập, gợi ý nhập, sửa/gửi duyệt/hủy phiếu, báo cáo hao hụt, sửa NCC
  — `services/admin/inventory.service.ts`, `types/admin-inventory.ts`, `pages/admin/AdminInventoryPages.tsx`
- [X] F6 Admin CRM, báo cáo, tài chính: sửa khuyến mãi, quà đổi điểm, hạng thành viên, chi tiết khách, báo cáo khách, xuất Excel, xuất HĐĐT cho đơn, rà soát thanh toán
  — `services/admin/crm.service.ts`, `types/admin-crm.ts`, `pages/admin/{AdminCrmPages,AdminReportsPages,AdminOrdersPage,AdminFinanceSystemPages}.tsx`

## Đợt A2 — BE thêm API còn thiếu (worktree riêng)

- [X] B1 Bán hàng/báo cáo (migration V17): dashboard theo kỳ (so kỳ trước, đơn hủy, theo kênh thanh toán); giá vốn công thức theo biến thể; khung giờ bán của món (chặn đặt ngoài giờ); tên món trong hàng chờ công khai
- [X] B2 Nhân sự/kho/cài đặt (migration V18–V19): gửi phiếu lương; nhân viên xin tạm ứng + duyệt; cài đặt máy in và định mức hao hụt; tỷ lệ hao hụt khi kiểm kho

## Đợt B — FE cho API mới (sau A2)

- [X] FB1 Dashboard, công thức, khung giờ bán, màn gọi số
- [X] FB2 Phiếu lương, xin tạm ứng, cài đặt máy in, hao hụt kiểm kho

## Kiểm tra

- FE: `cd cafe-fe && npm run lint && npm run build && npm test`
- BE: `cd cafe-be && ./mvnw test`

## Đợt C — Khách + sửa sau review (02/12/2026)

- [X] B3 GET /api/me/swaps; B4 chi tạm ứng idempotent; B5 tùy chọn món + báo giá (V20); B6 dữ liệu màn khách (V21)
- [X] FB3, FC1–FC3: đổi ca của tôi, POS ngoài giờ, tùy chọn/báo giá khách + POS, tài khoản/tích điểm/theo dõi
- [X] Review (review-2026-12-02.md): R1 (V22), R2, FR; thêm remainingAmount cho hóa đơn; sửa deadlock requireGuestToken
- Kiểm tra cuối: FE 191/191, BE 257/257, lint + build đạt
