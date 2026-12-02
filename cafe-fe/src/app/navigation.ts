export interface StaffPage {
  path: string;
  label: string;
  permission: string;
  group: string;
  /** Các route khác cũng tính là đang ở mục này (vd. danh mục và topping chung một mục). */
  also?: string[];
}
function page(path: string, label: string, permission: string, group = '', also?: string[]): StaffPage {
  return { path, label, permission, group, also };
}
// Thứ tự và nhãn theo PosBar trong canvas.
export const posPages = [
  page('/pos', 'Bán hàng', 'ORDER_CREATE'),
  page('/pos/tables', 'Bàn', 'ORDER_CREATE'),
  page('/pos/orders', 'Đơn', 'ORDER_CREATE'),
  page('/pos/kitchen', 'Pha chế', 'KITCHEN_UPDATE'),
  page('/pos/invoices', 'Hóa đơn', 'ORDER_PAYMENT'),
  page('/pos/close-shift', 'Chốt ca', 'CASH_SHIFT'),
];
// Nhóm, thứ tự và nhãn theo AdminNav trong canvas. "Màn bán hàng" do AdminLayout chèn vào nhóm Điều hành.
export const adminPages = [
  page('/admin', 'Tổng quan', 'SHIFT_MANAGE', 'Điều hành'),
  page('/admin/orders', 'Đơn hàng', 'ORDER_CREATE', 'Điều hành'),
  page('/admin/customers', 'Khách hàng', 'PRODUCT_MANAGE', 'Điều hành'),
  page('/admin/products', 'Món', 'PRODUCT_MANAGE', 'Thực đơn'),
  page('/admin/categories', 'Danh mục, topping', 'PRODUCT_MANAGE', 'Thực đơn', ['/admin/options']),
  page('/admin/recipes', 'Công thức', 'PRODUCT_MANAGE', 'Thực đơn'),
  page('/admin/promotions', 'Khuyến mãi', 'PRODUCT_MANAGE', 'Thực đơn'),
  page('/admin/inventory', 'Tồn kho', 'STOCK_MANAGE', 'Kho'),
  page('/admin/receipts', 'Nhập kho', 'STOCK_MANAGE', 'Kho'),
  page('/admin/stocktakes', 'Kiểm kho', 'STOCK_MANAGE', 'Kho'),
  page('/admin/waste', 'Xuất hủy', 'STOCK_MANAGE', 'Kho'),
  page('/admin/suppliers', 'Nhà cung cấp', 'STOCK_MANAGE', 'Kho'),
  page('/admin/employees', 'Nhân viên', 'USER_MANAGE', 'Nhân sự'),
  page('/admin/shifts', 'Xếp ca', 'SHIFT_MANAGE', 'Nhân sự'),
  page('/admin/attendance', 'Chấm công', 'SHIFT_MANAGE', 'Nhân sự'),
  page('/admin/payroll', 'Bảng lương', 'PAYROLL_VIEW', 'Nhân sự'),
  page('/admin/roles', 'Phân quyền', 'USER_MANAGE', 'Nhân sự'),
  page('/admin/reports/sales', 'Doanh thu', 'REPORT_VIEW', 'Tài chính', ['/admin/reports']),
  page('/admin/reports/profit', 'Lãi lỗ', 'REPORT_VIEW', 'Tài chính'),
  page('/admin/reports/products', 'Hiệu quả món', 'REPORT_VIEW', 'Tài chính'),
  page('/admin/cashbook', 'Thu chi', 'REPORT_VIEW', 'Tài chính'),
  page('/admin/cash-shifts', 'Ca két', 'CASH_APPROVE', 'Tài chính'),
  page('/admin/einvoices', 'Hóa đơn điện tử', 'REPORT_VIEW', 'Tài chính'),
  page('/admin/audit-logs', 'Nhật ký', 'REPORT_VIEW', 'Hệ thống'),
  page('/admin/settings', 'Cài đặt', 'USER_MANAGE', 'Hệ thống'),
];
export const customerNav = [
  { path: '/', label: 'Trang chủ' }, { path: '/menu', label: 'Thực đơn' },
  { path: '/orders', label: 'Đơn hàng' }, { path: '/loyalty', label: 'Tích điểm' },
  { path: '/profile', label: 'Tài khoản' },
];
