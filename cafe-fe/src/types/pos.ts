import type { CustomerOrderResponse, KitchenStatus, OrderChannel, OrderItemRequest, OrderSource, OrderStatus, PaymentStatus } from './customer';

export interface PosOptionGroup {
  id: number;
  name: string;
  required: boolean;
  minSelect: number;
  maxSelect: number;
  values: { id: number; name: string; price: number; available: boolean; default: boolean }[];
}

export interface PosQuoteRequest {
  channel: OrderChannel;
  pos: true;
  items: OrderItemRequest[];
}

export interface PosQuoteResponse {
  items: { variantId: number; quantity: number; unitPrice: number; lineTotal: number }[];
  subtotal: number;
  promotionDiscount: number;
  pointsDiscount: number;
  total: number;
  warnings: string[];
}

export interface PosCustomerCreateRequest {
  fullName: string;
  phone: string;
  email?: string;
}

export interface PosAvailablePromotion {
  id: number;
  code: string | null;
  name: string;
  kind: string;
  stackable: boolean;
  estimatedDiscount: number;
  best: boolean;
}

export interface PosApplyPromotionRequest {
  code?: string;
  promotionId?: number;
}

export interface PosUpdateItemRequest {
  quantity?: number;
  note?: string;
}

export type PaymentMethod = 'CASH' | 'BANK_QR' | 'CARD' | 'EWALLET';

export interface CashShiftResponse {
  id: number;
  register: string;
  status: 'OPEN' | 'CLOSED' | 'APPROVED';
  openedBy: number;
  openedAt: string;
  openingCash: number;
  closedBy: number | null;
  closedAt: string | null;
  expectedCash: number | null;
  countedCash: number | null;
  difference: number | null;
  reason: string | null;
  leftForNext: number | null;
  approvedBy: number | null;
  approvedAt: string | null;
  cashSales: number;
  cashRefunds: number;
}

export interface OrderPaymentSummary {
  id: number;
  method: string;
  amount: number;
  status: string;
  paidAt: string | null;
}

export interface PosOrderResponse extends CustomerOrderResponse {
  warnings?: string[];
  payments: OrderPaymentSummary[];
  pickupAt?: string | null;
  cupName?: string | null;
}

export interface KitchenItemResponse {
  id: number;
  productName: string;
  variantName: string;
  quantity: number;
  station: string;
  kitchenStatus: KitchenStatus;
  note: string | null;
  options: string | null;
}

export interface KitchenOrderResponse {
  orderId: number;
  code: string;
  channel: OrderChannel;
  tableCode: string | null;
  queueNumber: number | null;
  overdue: boolean;
  createdAt: string;
  pickupAt?: string | null;
  cupName?: string | null;
  items: KitchenItemResponse[];
}

export interface TableOrderResponse {
  id: number;
  code: string;
  channel: OrderChannel;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  total: number;
}

export interface TableStatusResponse {
  id: number;
  code: string;
  area: string;
  seats: number;
  state: 'AVAILABLE' | 'OCCUPIED' | 'CLEANING' | 'RESERVED';
  orderCount: number;
  openTotal: number;
  since: string | null;
  orders: TableOrderResponse[];
}

export interface ReservationResponse {
  id: number;
  tableId: number;
  tableCode: string;
  customerId: number | null;
  guestName: string;
  guestPhone: string | null;
  guests: number;
  startsAt: string;
  endsAt: string;
  status: 'BOOKED' | 'SEATED' | 'NO_SHOW' | 'CANCELLED';
  createdAt: string;
}

export interface PaymentResponse {
  id: number;
  orderId: number;
  method: PaymentMethod;
  amount: number;
  tendered: number | null;
  changeDue: number | null;
  status: PaymentStatus;
  paidAt: string | null;
  refunds?: { id: number; amount: number }[] | null;
}

export interface InvoiceDiscountResponse {
  id: number;
  kind: string;
  promotionId: number | null;
  amount: number;
  reason: string | null;
  approvedBy: number | null;
  createdAt: string;
}

export interface InvoiceResponse {
  /** Chỉ sử dụng nếu backend bổ sung số còn phải thu đã đối soát. */
  remainingAmount?: number;
  orderId: number;
  orderCode: string;
  businessDate: string;
  channel: OrderChannel;
  source: OrderSource;
  tableCode: string | null;
  queueNumber: number | null;
  guestName: string | null;
  guestPhone: string | null;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  subtotal: number;
  discountAmount: number;
  pointsUsed: number;
  pointsDiscount: number;
  total: number;
  paidTotal: number;
  refundedTotal: number;
  netPaidTotal: number;
  createdAt: string;
  completedAt: string | null;
  items: CustomerOrderResponse['items'];
  discounts: InvoiceDiscountResponse[];
  payments: PaymentResponse[];
}

export interface InvoiceSummaryResponse {
  orderId: number;
  orderCode: string;
  businessDate: string;
  channel: OrderChannel;
  tableCode: string | null;
  guestName: string | null;
  guestPhone: string | null;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  total: number;
  paidTotal: number;
  refundedTotal: number;
  createdAt: string;
  completedAt: string | null;
}

export interface ApprovalResponse {
  approvalToken: string;
}

export interface SplitOrderResponse {
  originalOrder: PosOrderResponse;
  splitOrder: PosOrderResponse;
}

export interface MeScheduleItem {
  id: number;
  employeeId: number;
  employeeCode: string;
  employeeName: string;
  templateId: number;
  templateCode: string;
  templateName: string;
  workDate: string;
  startsAt: string;
  endsAt: string;
  status: string;
}

export interface MeAttendanceItem {
  id: number;
  workDate: string;
  checkIn: string;
  checkOut: string | null;
  workedMinutes: number | null;
  overtimeMinutes: number;
  missingMinutes: number;
  outsideShift: boolean;
  status: string;
}

export interface MePayslipItem {
  id: number;
  periodId: number;
  periodMonth: string;
  periodStatus: 'DRAFT' | 'FINALIZED' | 'PAID';
  workedDays: string;
  workedHours: string;
  basePay: number;
  overtimePay: number;
  allowance: number;
  bonus: number;
  shortTime: number;
  insurance: number;
  incomeTax: number;
  advance: number;
  grossPay: number;
  netPay: number;
  confirmedAt: string | null;
}
export interface MySwapRequest {
  id: number;
  assignmentId: number;
  workDate: string;
  templateCode: string | null;
  startsAt: string;
  endsAt: string;
  requestedBy: number;
  requestedByName: string;
  swapWith: number | null;
  swapWithName: string | null;
  status: string;
  decidedBy: number | null;
  createdAt: string;
  canAccept: boolean;
  canDecline: boolean;
  canCancel: boolean;
}
