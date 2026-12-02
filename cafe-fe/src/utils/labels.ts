// Nhãn tiếng Việt cho mã enum từ backend. Mã chưa có nhãn thì hiện nguyên mã để không mất thông tin.
const ORDER_STATUS: Record<string, string> = {
  PENDING: 'Mới', CONFIRMED: 'Đã nhận', PREPARING: 'Đang pha', READY: 'Sẵn sàng', COMPLETED: 'Hoàn thành', CANCELLED: 'Đã hủy',
};
const PAYMENT_STATUS: Record<string, string> = {
  UNPAID: 'Chưa trả', PENDING: 'Đang chờ', PAID: 'Đã thanh toán', FAILED: 'Thất bại', REFUNDED: 'Đã hoàn tiền',
};
const EMPLOYMENT_TYPE: Record<string, string> = { FULL_TIME: 'Toàn thời gian', PART_TIME: 'Bán thời gian' };
const EMPLOYEE_STATUS: Record<string, string> = { ACTIVE: 'Đang làm', ON_LEAVE: 'Tạm nghỉ', TERMINATED: 'Đã nghỉ' };
const PAYROLL_STATUS: Record<string, string> = { DRAFT: 'Nháp', FINALIZED: 'Đã chốt', PAID: 'Đã trả' };

const pick = (map: Record<string, string>) => (code: string | null | undefined) => (code ? map[code] ?? code : '');

export const orderStatusLabel = pick(ORDER_STATUS);
export const paymentStatusLabel = pick(PAYMENT_STATUS);
export const employmentTypeLabel = pick(EMPLOYMENT_TYPE);
export const employeeStatusLabel = pick(EMPLOYEE_STATUS);
export const payrollStatusLabel = pick(PAYROLL_STATUS);

export const kitchenStatusLabel = pick({
  QUEUED: 'Chờ pha', PREPARING: 'Đang pha', READY: 'Sẵn sàng', SERVED: 'Đã giao', CANCELLED: 'Đã hủy',
});

export const paymentMethodLabel = pick({ CASH: 'Tiền mặt', BANK_QR: 'Chuyển khoản QR', CARD: 'Thẻ', EWALLET: 'Ví điện tử' });
export const recipeChannelLabel = pick({ ALL: 'Tất cả', DINE_IN: 'Tại chỗ', TAKEAWAY: 'Mang đi' });
export const swapStatusLabel = pick({ REQUESTED: 'Chờ phản hồi', ACCEPTED: 'Chờ quản lý duyệt', APPROVED: 'Đã duyệt', REJECTED: 'Đã từ chối', CANCELLED: 'Đã hủy' });
