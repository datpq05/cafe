export type CashFund = 'CASH' | 'BANK';
export type CashDirection = 'IN' | 'OUT';

export interface AdminDashboardResponse {
  businessDate: string;
  revenue: number;
  orderCount: number;
  dineInOrders: number;
  takeawayOrders: number;
  averageOrderValue: number;
  hourlyOrders: { hour: number; orders: number }[];
  topProducts: { productId: number; productName: string; quantity: number; grossSales: number }[];
  pendingTasks: {
    leaveRequests: number;
    swapRequests: number;
    unapprovedCashShifts: number;
    lowOrNegativeStock: number;
    expiringStock: number;
  };
}

export interface AdminOrderRow {
  id: number;
  code: string;
  businessDate: string;
  channel: string;
  source: string;
  status: string;
  paymentStatus: string;
  subtotal: number;
  discountAmount: number;
  pointsDiscount: number;
  total: number;
  refunded: number;
  netRevenue: number;
  cashierName: string | null;
  createdAt: string;
}

export interface AdminProductRow {
  id: number;
  sku: string;
  name: string;
  categoryId: number;
  categoryName: string;
  status: string;
  badge: string | null;
  version: number;
  variants: { id: number; name: string; price: number; active: boolean }[];
}

export interface AdminCategoryRow {
  id: number;
  name: string;
  displayOrder: number;
  active: boolean;
}

export interface AdminOptionGroup {
  id: number;
  name: string;
  kind: 'SINGLE' | 'MULTI';
  required: boolean;
  minSelect: number;
  maxSelect: number | null;
}

export interface AdminPromotionRow {
  id: number;
  code: string | null;
  name: string;
  kind: string;
  value: number | null;
  minOrder: number;
  active: boolean;
  usedCount: number;
}

export interface AdminIngredientRow {
  id: number;
  code: string;
  name: string;
  kind: string;
  unit: string;
  onHand: number | string;
  stockValue: number;
  lastUnitCost: number | string;
  minStock: number | string;
  stockState: 'NEGATIVE' | 'LOW' | 'EXPIRING' | 'OK';
  purchaseUnits?: { id: number; name: string; factor: number | string }[];
}

export interface AdminStockDocumentRow {
  id: number;
  code: string;
  kind: 'RECEIPT' | 'RETURN' | 'COUNT' | 'WASTE' | 'ADJUSTMENT';
  status: 'DRAFT' | 'PENDING' | 'POSTED' | 'CANCELLED';
  supplierId: number | null;
  supplierName: string | null;
  totalAmount: number;
  reason: string | null;
  createdAt: string;
}

export interface AdminSupplierRow {
  id: number;
  name: string;
  phone: string | null;
  taxCode: string | null;
  supplies: string | null;
  paymentTermDays: number;
  debt?: number;
  nextDue?: string | null;
}

export interface AdminEmployeeRow {
  id: number;
  code: string;
  fullName: string;
  phone: string | null;
  position: string;
  employmentType: string;
  status: string;
  roles: string[];
}

export interface AdminRolePermission {
  permissionCode: string;
  requiresPin: boolean;
}

export interface AdminRoleRow {
  id: number;
  code: string;
  name: string;
  permissions: AdminRolePermission[];
}

export interface AdminPermissionOption {
  code: string;
  name: string;
}

export interface AdminShiftTemplate {
  id: number;
  code: string;
  name: string;
  startTime: string;
  endTime: string;
}

export interface AdminScheduleAssignment {
  id: number;
  employeeId: number;
  employeeCode: string;
  employeeName: string;
  templateId: number;
  templateCode: string;
  workDate: string;
  status: string;
}

export interface AdminPayrollPeriod {
  id: number;
  periodMonth: string;
  status: 'DRAFT' | 'FINALIZED' | 'PAID';
  totalNetPay: number;
  totalEmployerInsurance: number;
}

export interface AdminPayslipRow {
  id: number;
  employeeId: number;
  employeeCode: string;
  employeeName: string;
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

export interface AdminPayrollDetail {
  period: AdminPayrollPeriod;
  payslips: AdminPayslipRow[];
  pendingAttendances: { employeeName: string; workDate: string; status: string }[];
  negativeNetEmployees: string[];
}

export interface SalesReportResponse {
  from: string;
  to: string;
  groupBy: string;
  totalOrders: number;
  totalGrossRevenue: number;
  totalDiscountAmount: number;
  totalRefundAmount: number;
  totalNetRevenue: number;
  totalCost: number;
  rows: {
    key: string;
    label: string;
    orderCount: number;
    grossRevenue: number;
    discountAmount: number;
    refundAmount: number;
    netRevenue: number;
    cost: number;
  }[];
}

export interface ProductReportResponse {
  from: string;
  to: string;
  medianQty: number | null;
  medianMarginPercent: number | null;
  rows: {
    productId: number;
    productName: string;
    categoryName: string;
    qtySold: number;
    grossRevenue: number;
    cost: number;
    profit: number;
    marginPercent: number | string;
    quadrant: string | null;
  }[];
}

export interface ProfitReportResponse {
  month: string;
  revenue: number;
  cogs: number;
  payroll: number;
  operating: number;
  shrinkage: number;
  otherIncome: number;
  profitBeforeTax: number;
  payrollStatus: string;
  payrollFinalized: boolean;
  note: string | null;
}

export interface CashTransactionRow {
  id: number;
  code: string;
  businessDate: string;
  fund: CashFund;
  direction: CashDirection;
  categoryCode: string;
  categoryName: string;
  amount: number;
  reversesId: number | null;
  reversed: boolean;
  note: string;
  createdByName: string;
  createdAt: string;
}

export interface FundBalanceRow {
  fund: string;
  salesIn: number;
  salesRefund: number;
  cashIn: number;
  cashOut: number;
  balance: number;
}

export interface EInvoiceRow {
  simulated: boolean;
  label: string;
  id: number;
  orderId: number;
  adjustsId: number | null;
  status: 'PENDING' | 'ISSUED' | 'ERROR' | 'ADJUSTED';
  invoiceNumber: string | null;
  taxAuthorityCode: string | null;
  buyerName: string | null;
  buyerTaxCode: string | null;
  buyerEmail: string | null;
  amount: number;
  errorMessage: string | null;
  issuedAt: string | null;
  createdAt: string;
}

export interface SettingRow {
  key: string;
  value: unknown;
  description: string;
  type: 'TEXT' | 'TIME' | 'INTEGER' | 'BOOLEAN' | 'STRING_LIST';
  min: number | null;
  max: number | null;
}

export interface AuditLogRow {
  id: number;
  employeeId: number | null;
  employeeName: string | null;
  action: string;
  module: string;
  recordId: string | null;
  oldValue: unknown;
  newValue: unknown;
  createdAt: string;
}

export interface AdminCashShiftRow {
  id: number;
  register: string;
  openedByName: string;
  closedByName: string | null;
  approvedByName: string | null;
  status: string;
  openingCash: number;
  expectedCash: number;
  countedCash: number | null;
  difference: number | null;
  reason: string | null;
  openedAt: string;
}
