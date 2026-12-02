// Nhãn tiếng Việt cho mã enum từ backend — nguồn DUY NHẤT, mọi màn hình phải hiển thị qua các hàm ở đây.
// Mã chưa có nhãn thì hiện nguyên mã để không mất thông tin (và labels.test.ts sẽ báo thiếu).

type LabelMap = Record<string, string>;
const pick = (map: LabelMap) => (code: string | null | undefined) => (code ? map[code] ?? code : '');

// ---- Đơn hàng, thanh toán, pha chế ----
export const ORDER_STATUS: LabelMap = {
  PENDING: 'Mới', CONFIRMED: 'Đã nhận', PREPARING: 'Đang pha', READY: 'Sẵn sàng', COMPLETED: 'Hoàn thành', CANCELLED: 'Đã hủy',
};
export const PAYMENT_STATUS: LabelMap = {
  UNPAID: 'Chưa trả', PENDING: 'Đang chờ', PAID: 'Đã thanh toán', FAILED: 'Thất bại', REFUNDED: 'Đã hoàn tiền',
};
export const KITCHEN_STATUS: LabelMap = {
  QUEUED: 'Chờ pha', PREPARING: 'Đang pha', READY: 'Sẵn sàng', SERVED: 'Đã giao', CANCELLED: 'Đã hủy',
};
export const ORDER_CHANNEL: LabelMap = { DINE_IN: 'Tại chỗ', TAKEAWAY: 'Mang đi' };
export const ORDER_SOURCE: LabelMap = { POS: 'Tại quầy', WEB: 'Web', QR: 'QR tại bàn' };
export const PAYMENT_METHOD: LabelMap = { CASH: 'Tiền mặt', BANK_QR: 'Chuyển khoản QR', CARD: 'Thẻ', EWALLET: 'Ví điện tử' };
export const PAYMENT_PROVIDER: LabelMap = { VNPAY: 'VNPAY', MOMO: 'MoMo' };
export const DISCOUNT_KIND: LabelMap = { PROMOTION: 'Khuyến mãi', TIER: 'Ưu đãi hạng', REWARD: 'Quà đổi điểm', MANUAL: 'Giảm tay' };
export const EINVOICE_STATUS: LabelMap = { PENDING: 'Chờ phát hành', ISSUED: 'Đã phát hành', ERROR: 'Lỗi', ADJUSTED: 'Đã điều chỉnh' };
export const GATEWAY_EVENT_KIND: LabelMap = { IPN: 'Thông báo IPN', RETURN: 'Trang trả về', QUERY: 'Tra cứu', REFUND: 'Hoàn tiền' };
export const GATEWAY_EVENT_OUTCOME: LabelMap = { APPLIED: 'Đã ghi nhận', DUPLICATE: 'Trùng lặp', REJECTED: 'Bị từ chối', NEEDS_REVIEW: 'Cần rà soát' };

// ---- Bàn, đặt chỗ ----
export const TABLE_STATUS: LabelMap = { AVAILABLE: 'Trống', OCCUPIED: 'Có khách', RESERVED: 'Đã đặt', CLEANING: 'Đang dọn' };
export const RESERVATION_STATUS: LabelMap = { BOOKED: 'Đã đặt', SEATED: 'Đã vào bàn', NO_SHOW: 'Không đến', CANCELLED: 'Đã hủy' };

// ---- Thực đơn ----
export const PRODUCT_STATUS: LabelMap = { ACTIVE: 'Đang bán', SOLD_OUT: 'Tạm hết', INACTIVE: 'Ngừng bán' };
export const PRODUCT_BADGE: LabelMap = { BEST: 'Bán chạy', NEW: 'Món mới', POPULAR: 'Phổ biến' };
export const STATION: LabelMap = { BAR: 'Quầy pha chế', BAKERY: 'Quầy bánh' };
export const OPTION_GROUP_KIND: LabelMap = { SUGAR: 'Đường', ICE: 'Đá', TEMPERATURE: 'Nóng/lạnh', TOPPING: 'Topping', OTHER: 'Khác' };
export const SELECTION_MODE: LabelMap = { SINGLE: 'Chọn một', MULTI: 'Chọn nhiều' };
export const RECIPE_CHANNEL: LabelMap = { ALL: 'Tất cả', DINE_IN: 'Tại chỗ', TAKEAWAY: 'Mang đi' };
export const MEDIA_PROVIDER: LabelMap = { CLOUDINARY: 'Cloudinary', LOCAL: 'Máy chủ' };

// ---- Khuyến mãi, khách hàng, tích điểm ----
export const PROMOTION_KIND: LabelMap = {
  PERCENT: 'Giảm theo %', FIXED: 'Giảm số tiền', BUY_X_GET_Y: 'Mua X tặng Y',
  FREE_TOPPING: 'Tặng topping', FREE_DRINK: 'Tặng đồ uống', COMBO: 'Combo',
};
export const REWARD_KIND: LabelMap = { VOUCHER: 'Phiếu quà', DISCOUNT: 'Giảm giá', FREE_DRINK: 'Tặng đồ uống', FREE_TOPPING: 'Tặng topping' };
export const POINTS_KIND: LabelMap = {
  EARN: 'Tích điểm', REDEEM_ORDER: 'Dùng điểm cho đơn', REDEEM_REWARD: 'Đổi quà', ADJUST: 'Điều chỉnh', REVERSE: 'Hoàn điểm',
};
export const NOTIFICATION_KIND: LabelMap = { ORDER: 'Đơn hàng', PAYMENT: 'Thanh toán', PROMOTION: 'Khuyến mãi', LOYALTY: 'Tích điểm', VOUCHER: 'Phiếu quà' };

// ---- Kho ----
export const STOCK_DOCUMENT_KIND: LabelMap = {
  RECEIPT: 'Nhập kho', RETURN: 'Trả hàng', COUNT: 'Kiểm kho', WASTE: 'Xuất hủy', ADJUSTMENT: 'Điều chỉnh', SALE: 'Bán hàng',
};
export const STOCK_DOCUMENT_STATUS: LabelMap = { DRAFT: 'Nháp', PENDING: 'Chờ duyệt', SUBMITTED: 'Chờ duyệt', POSTED: 'Đã ghi sổ', CANCELLED: 'Đã hủy' };
export const STOCK_STATE: LabelMap = { OK: 'Đủ', LOW: 'Cần nhập', NEGATIVE: 'Âm kho', EXPIRING: 'Gần hết hạn' };
export const INGREDIENT_KIND: LabelMap = { RAW: 'Nguyên liệu', PACKAGING: 'Bao bì', SEMI_FINISHED: 'Bán thành phẩm', RESALE: 'Hàng bán lại' };
export const INGREDIENT_UNIT: LabelMap = { g: 'g', ml: 'ml', pcs: 'cái' };

// ---- Nhân sự, ca, lương ----
export const EMPLOYMENT_TYPE: LabelMap = { FULL_TIME: 'Toàn thời gian', PART_TIME: 'Bán thời gian' };
export const EMPLOYEE_STATUS: LabelMap = { ACTIVE: 'Đang làm', ON_LEAVE: 'Tạm nghỉ', TERMINATED: 'Đã nghỉ' };
export const PAY_TYPE: LabelMap = { MONTHLY: 'Theo tháng', HOURLY: 'Theo giờ', PER_SHIFT: 'Theo ca' };
export const PAYROLL_STATUS: LabelMap = { DRAFT: 'Nháp', FINALIZED: 'Đã chốt', PAID: 'Đã trả' };
export const ATTENDANCE_STATUS: LabelMap = { OPEN: 'Chưa duyệt', APPROVED: 'Đã duyệt' };
export const ATTENDANCE_METHOD: LabelMap = { POS: 'Máy POS', PHONE: 'Điện thoại', MANUAL: 'Quản lý nhập' };
export const SHIFT_ASSIGNMENT_STATUS: LabelMap = { DRAFT: 'Nháp', PUBLISHED: 'Đã công bố', CANCELLED: 'Đã hủy' };
export const LEAVE_KIND: LabelMap = { PAID: 'Nghỉ có lương', UNPAID: 'Nghỉ không lương', SICK: 'Nghỉ ốm' };
export const LEAVE_STATUS: LabelMap = { REQUESTED: 'Chờ duyệt', APPROVED: 'Đã duyệt', REJECTED: 'Đã từ chối' };
export const SWAP_STATUS: LabelMap = { REQUESTED: 'Chờ phản hồi', ACCEPTED: 'Chờ quản lý duyệt', APPROVED: 'Đã duyệt', REJECTED: 'Đã từ chối', CANCELLED: 'Đã hủy' };
export const ADVANCE_REQUEST_STATUS: LabelMap = { PENDING: 'Chờ duyệt', APPROVED: 'Đã duyệt', REJECTED: 'Đã từ chối' };

// ---- Tài chính, báo cáo ----
export const CASH_SHIFT_STATUS: LabelMap = { OPEN: 'Đang mở', CLOSED: 'Đã chốt', APPROVED: 'Đã duyệt' };
export const CASH_FUND: LabelMap = { CASH: 'Tiền mặt', BANK: 'Ngân hàng' };
export const CASH_DIRECTION: LabelMap = { IN: 'Thu', OUT: 'Chi' };
export const REPORT_GROUP: LabelMap = { OPERATING: 'Chi phí vận hành', PURCHASE: 'Nhập hàng', PAYROLL: 'Lương', OTHER_INCOME: 'Thu khác', TRANSFER: 'Chuyển quỹ' };
export const SALES_GROUP_BY: LabelMap = { DAY: 'Ngày', MONTH: 'Tháng', CATEGORY: 'Danh mục', CHANNEL: 'Kênh bán', METHOD: 'Hình thức thanh toán', CASHIER: 'Thu ngân' };
export const DASHBOARD_PERIOD: LabelMap = { TODAY: 'Hôm nay', WEEK: '7 ngày', MONTH: '30 ngày' };
export const SETTING_TYPE: LabelMap = { TEXT: 'Chữ', INTEGER: 'Số nguyên', BOOLEAN: 'Bật/tắt', TIME: 'Giờ', STRING_LIST: 'Danh sách' };

export const orderStatusLabel = pick(ORDER_STATUS);
export const paymentStatusLabel = pick(PAYMENT_STATUS);
export const kitchenStatusLabel = pick(KITCHEN_STATUS);
export const orderChannelLabel = pick(ORDER_CHANNEL);
export const orderSourceLabel = pick(ORDER_SOURCE);
export const paymentMethodLabel = pick(PAYMENT_METHOD);
export const paymentProviderLabel = pick(PAYMENT_PROVIDER);
export const discountKindLabel = pick(DISCOUNT_KIND);
export const einvoiceStatusLabel = pick(EINVOICE_STATUS);
export const gatewayEventKindLabel = pick(GATEWAY_EVENT_KIND);
export const gatewayEventOutcomeLabel = pick(GATEWAY_EVENT_OUTCOME);
export const tableStatusLabel = pick(TABLE_STATUS);
export const reservationStatusLabel = pick(RESERVATION_STATUS);
export const productStatusLabel = pick(PRODUCT_STATUS);
export const productBadgeLabel = pick(PRODUCT_BADGE);
export const stationLabel = pick(STATION);
export const optionGroupKindLabel = pick(OPTION_GROUP_KIND);
export const selectionModeLabel = pick(SELECTION_MODE);
export const recipeChannelLabel = pick(RECIPE_CHANNEL);
export const mediaProviderLabel = pick(MEDIA_PROVIDER);
export const promotionKindLabel = pick(PROMOTION_KIND);
export const rewardKindLabel = pick(REWARD_KIND);
export const pointsKindLabel = pick(POINTS_KIND);
export const notificationKindLabel = pick(NOTIFICATION_KIND);
export const stockDocumentKindLabel = pick(STOCK_DOCUMENT_KIND);
export const stockDocumentStatusLabel = pick(STOCK_DOCUMENT_STATUS);
export const stockStateLabel = pick(STOCK_STATE);
export const ingredientKindLabel = pick(INGREDIENT_KIND);
export const ingredientUnitLabel = pick(INGREDIENT_UNIT);
export const employmentTypeLabel = pick(EMPLOYMENT_TYPE);
export const employeeStatusLabel = pick(EMPLOYEE_STATUS);
export const payTypeLabel = pick(PAY_TYPE);
export const payrollStatusLabel = pick(PAYROLL_STATUS);
export const attendanceStatusLabel = pick(ATTENDANCE_STATUS);
export const attendanceMethodLabel = pick(ATTENDANCE_METHOD);
export const shiftAssignmentStatusLabel = pick(SHIFT_ASSIGNMENT_STATUS);
export const leaveKindLabel = pick(LEAVE_KIND);
export const leaveStatusLabel = pick(LEAVE_STATUS);
export const swapStatusLabel = pick(SWAP_STATUS);
export const advanceRequestStatusLabel = pick(ADVANCE_REQUEST_STATUS);
export const cashShiftStatusLabel = pick(CASH_SHIFT_STATUS);
export const cashFundLabel = pick(CASH_FUND);
export const cashDirectionLabel = pick(CASH_DIRECTION);
export const reportGroupLabel = pick(REPORT_GROUP);
export const salesGroupByLabel = pick(SALES_GROUP_BY);
export const dashboardPeriodLabel = pick(DASHBOARD_PERIOD);
export const settingTypeLabel = pick(SETTING_TYPE);
