import { http } from './http';
import type { PageResponse } from '../types/api';
import type {
  CashDirection,
  CashFund,
  AdminCashShiftRow,
  AdminCategoryRow,
  AdminDashboardResponse,
  AdminEmployeeRow,
  AdminIngredientRow,
  AdminOptionGroup,
  AdminOrderRow,
  AdminPayrollDetail,
  AdminPayrollPeriod,
  AdminPermissionOption,
  AdminProductRow,
  AdminPromotionRow,
  AdminRolePermission,
  AdminRoleRow,
  AdminScheduleAssignment,
  AdminShiftTemplate,
  AdminStockDocumentRow,
  AdminSupplierRow,
  AuditLogRow,
  CashTransactionRow,
  EInvoiceRow,
  FundBalanceRow,
  ProductReportResponse,
  ProfitReportResponse,
  SalesReportResponse,
  SettingRow,
} from '../types/admin';

function unwrapItems<T>(data: T[] | { items?: T[] } | null | undefined): T[] {
  return Array.isArray(data) ? data : (data?.items ?? []);
}

export const adminService = {
  async dashboard(signal?: AbortSignal): Promise<AdminDashboardResponse> {
    return (await http.get<AdminDashboardResponse>('/api/admin/dashboard', { signal })).data;
  },

  async listOrders(params: { status?: string; channel?: string; page?: number; size?: number }, signal?: AbortSignal): Promise<PageResponse<AdminOrderRow>> {
    return (await http.get<PageResponse<AdminOrderRow>>('/api/admin/orders', { params, signal })).data;
  },

  async listCategories(signal?: AbortSignal): Promise<AdminCategoryRow[]> {
    return (await http.get<AdminCategoryRow[]>('/api/admin/categories', { signal })).data;
  },

  async createCategory(payload: { name: string; displayOrder: number; active: boolean }): Promise<AdminCategoryRow> {
    return (await http.post<AdminCategoryRow>('/api/admin/categories', payload)).data;
  },

  async listProducts(params?: { q?: string; page?: number; size?: number }, signal?: AbortSignal): Promise<PageResponse<AdminProductRow>> {
    return (await http.get<PageResponse<AdminProductRow>>('/api/admin/products', { params, signal })).data;
  },

  async getProduct(id: number, signal?: AbortSignal): Promise<AdminProductRow> {
    return (await http.get<AdminProductRow>(`/api/admin/products/${id}`, { signal })).data;
  },

  async updateProduct(id: number, payload: Record<string, unknown>): Promise<AdminProductRow> {
    return (await http.put<AdminProductRow>(`/api/admin/products/${id}`, payload)).data;
  },

  async createProduct(payload: Record<string, unknown>): Promise<AdminProductRow> {
    return (await http.post<AdminProductRow>('/api/admin/products', payload)).data;
  },

  async listOptionGroups(signal?: AbortSignal): Promise<AdminOptionGroup[]> {
    return (await http.get<AdminOptionGroup[]>('/api/admin/option-groups', { signal })).data;
  },

  async getVariantRecipe(variantId: number, signal?: AbortSignal): Promise<unknown[]> {
    const data = (await http.get<unknown[] | { items?: unknown[] }>(`/api/admin/variants/${variantId}/recipe`, { signal })).data;
    return unwrapItems(data);
  },

  async saveVariantRecipe(variantId: number, items: { ingredientId: number; quantity: number; appliesTo: string }[]): Promise<unknown> {
    return (await http.put(`/api/admin/variants/${variantId}/recipe`, { items })).data;
  },

  async listPromotions(signal?: AbortSignal): Promise<AdminPromotionRow[]> {
    const data = (
      await http.get<AdminPromotionRow[] | PageResponse<AdminPromotionRow>>('/api/admin/promotions', {
        params: { size: 200 },
        signal,
      })
    ).data;
    return unwrapItems(data);
  },

  async togglePromotion(id: number, active: boolean): Promise<AdminPromotionRow> {
    return (await http.patch<AdminPromotionRow>(`/api/admin/promotions/${id}/active`, { active })).data;
  },

  async listCustomers(q?: string, signal?: AbortSignal): Promise<{ id: number; fullName: string; phone: string | null; pointsBalance: number; totalSpent: number; tierName: string }[]> {
    return (await http.get('/api/admin/customers', { params: q ? { q } : undefined, signal })).data;
  },

  async adjustCustomerPoints(id: number, points: number, reason: string): Promise<unknown> {
    return (await http.post(`/api/admin/customers/${id}/points`, { points, reason })).data;
  },

  async listIngredients(signal?: AbortSignal): Promise<AdminIngredientRow[]> {
    const data = (
      await http.get<AdminIngredientRow[] | PageResponse<AdminIngredientRow>>('/api/admin/ingredients', {
        params: { size: 200 },
        signal,
      })
    ).data;
    return unwrapItems(data);
  },

  async listStockDocuments(kind?: string, signal?: AbortSignal): Promise<PageResponse<AdminStockDocumentRow>> {
    return (await http.get<PageResponse<AdminStockDocumentRow>>('/api/admin/stock-documents', {
      params: kind ? { kind } : undefined,
      signal,
    })).data;
  },

  async createStockDocument(payload: Record<string, unknown>, idempotencyKey: string): Promise<AdminStockDocumentRow> {
    return (await http.post<AdminStockDocumentRow>('/api/admin/stock-documents', payload, { idempotencyKey })).data;
  },

  async postStockDocument(id: number): Promise<AdminStockDocumentRow> {
    return (await http.post<AdminStockDocumentRow>(`/api/admin/stock-documents/${id}/post`)).data;
  },

  async listSuppliers(signal?: AbortSignal): Promise<AdminSupplierRow[]> {
    return (await http.get<AdminSupplierRow[]>('/api/admin/suppliers', { signal })).data;
  },

  async listSupplierDebts(signal?: AbortSignal): Promise<AdminSupplierRow[]> {
    return (await http.get<AdminSupplierRow[]>('/api/admin/suppliers/debts', { signal })).data;
  },

  async paySupplierDebt(id: number, payload: { amount: number; fund: CashFund; note: string }, idempotencyKey: string): Promise<unknown> {
    return (await http.post(`/api/admin/suppliers/${id}/payments`, payload, { idempotencyKey })).data;
  },

  async listEmployees(signal?: AbortSignal): Promise<AdminEmployeeRow[]> {
    return (await http.get<AdminEmployeeRow[]>('/api/admin/employees', { signal })).data;
  },

  async terminateEmployee(id: number, terminatedOn: string): Promise<void> {
    await http.post(`/api/admin/employees/${id}/terminate`, { terminatedOn });
  },

  async listRoles(signal?: AbortSignal): Promise<AdminRoleRow[]> {
    return (await http.get<AdminRoleRow[]>('/api/admin/roles', { signal })).data;
  },

  async listPermissions(signal?: AbortSignal): Promise<AdminPermissionOption[]> {
    return (await http.get<AdminPermissionOption[]>('/api/admin/permissions', { signal })).data;
  },

  async updateRole(id: number, payload: { name: string; permissions: AdminRolePermission[] }): Promise<AdminRoleRow> {
    return (await http.put<AdminRoleRow>(`/api/admin/roles/${id}`, payload)).data;
  },

  async listShiftTemplates(signal?: AbortSignal): Promise<AdminShiftTemplate[]> {
    return (await http.get<AdminShiftTemplate[]>('/api/admin/shift-templates', { signal })).data;
  },

  async getSchedule(week: string, signal?: AbortSignal): Promise<AdminScheduleAssignment[]> {
    const data = (
      await http.get<AdminScheduleAssignment[] | { assignments?: AdminScheduleAssignment[] }>('/api/admin/schedule', {
        params: { week },
        signal,
      })
    ).data;
    return Array.isArray(data) ? data : (data?.assignments ?? []);
  },

  async updateScheduleCells(
    cells: { employeeId: number; date: string; templateCode: string | null; assignmentId?: number | null }[],
  ): Promise<unknown> {
    return (await http.put('/api/admin/schedule/cells', { cells })).data;
  },

  async publishSchedule(week: string): Promise<void> {
    await http.post('/api/admin/schedule/publish', { week });
  },

  async listAttendances(date: string, signal?: AbortSignal): Promise<{ id: number; employeeName: string; workDate: string; checkIn: string; checkOut: string | null; status: string }[]> {
    return (await http.get('/api/admin/attendances', { params: { date }, signal })).data;
  },

  async approveAttendanceDay(date: string): Promise<void> {
    await http.post('/api/admin/attendances/approve-day', { date });
  },

  async listPayrolls(signal?: AbortSignal): Promise<AdminPayrollPeriod[]> {
    return (await http.get<AdminPayrollPeriod[]>('/api/admin/payrolls', { signal })).data;
  },

  async getPayrollDetail(id: number, signal?: AbortSignal): Promise<AdminPayrollDetail> {
    return (await http.get<AdminPayrollDetail>(`/api/admin/payrolls/${id}`, { signal })).data;
  },

  async createPayroll(periodMonth: string): Promise<AdminPayrollPeriod> {
    return (await http.post<AdminPayrollPeriod>('/api/admin/payrolls', { periodMonth: `${periodMonth}-01` })).data;
  },

  async calculatePayroll(id: number): Promise<AdminPayrollDetail> {
    return (await http.post<AdminPayrollDetail>(`/api/admin/payrolls/${id}/calculate`)).data;
  },

  async finalizePayroll(id: number): Promise<AdminPayrollDetail> {
    return (await http.post<AdminPayrollDetail>(`/api/admin/payrolls/${id}/finalize`)).data;
  },

  async payPayroll(id: number, fund: CashFund, idempotencyKey: string): Promise<AdminPayrollDetail> {
    return (await http.post<AdminPayrollDetail>(`/api/admin/payrolls/${id}/pay`, { fund }, { idempotencyKey })).data;
  },

  async salesReport(params: { from: string; to: string; groupBy: string }, signal?: AbortSignal): Promise<SalesReportResponse> {
    return (await http.get<SalesReportResponse>('/api/admin/reports/sales', { params, signal })).data;
  },

  async productsReport(params: { from: string; to: string }, signal?: AbortSignal): Promise<ProductReportResponse> {
    return (await http.get<ProductReportResponse>('/api/admin/reports/products', { params, signal })).data;
  },

  async profitReport(month: string, signal?: AbortSignal): Promise<ProfitReportResponse> {
    return (await http.get<ProfitReportResponse>('/api/admin/reports/profit', { params: { month }, signal })).data;
  },

  async listCashTransactions(params?: { fund?: string; direction?: string; page?: number; size?: number }, signal?: AbortSignal): Promise<PageResponse<CashTransactionRow>> {
    return (await http.get<PageResponse<CashTransactionRow>>('/api/admin/cash-transactions', { params, signal })).data;
  },

  async createCashTransaction(payload: {
    fund: CashFund;
    direction: CashDirection;
    categoryCode: string;
    amount: number;
    register?: string;
    note: string;
  }): Promise<CashTransactionRow> {
    return (await http.post<CashTransactionRow>('/api/admin/cash-transactions', payload)).data;
  },

  async reverseCashTransaction(id: number, note?: string): Promise<CashTransactionRow> {
    return (await http.post<CashTransactionRow>(`/api/admin/cash-transactions/${id}/reverse`, { note })).data;
  },

  async fundBalances(signal?: AbortSignal): Promise<FundBalanceRow[]> {
    return (await http.get<FundBalanceRow[]>('/api/admin/funds', { signal })).data;
  },

  async listAdminCashShifts(signal?: AbortSignal): Promise<AdminCashShiftRow[]> {
    return (await http.get<AdminCashShiftRow[]>('/api/admin/cash-shifts', { signal })).data;
  },

  async listEInvoices(params?: { status?: string; page?: number; size?: number }, signal?: AbortSignal): Promise<PageResponse<EInvoiceRow>> {
    return (await http.get<PageResponse<EInvoiceRow>>('/api/admin/einvoices', { params, signal })).data;
  },

  async retryEInvoice(id: number, buyerTaxCode?: string): Promise<EInvoiceRow> {
    return (await http.post<EInvoiceRow>(`/api/admin/einvoices/${id}/retry`, { buyerTaxCode })).data;
  },

  async adjustEInvoice(id: number, buyerName?: string): Promise<EInvoiceRow> {
    return (await http.post<EInvoiceRow>(`/api/admin/einvoices/${id}/adjust`, { buyerName })).data;
  },

  async listSettings(signal?: AbortSignal): Promise<SettingRow[]> {
    return (await http.get<SettingRow[]>('/api/admin/settings', { signal })).data;
  },

  async updateSettings(settings: Record<string, unknown>): Promise<SettingRow[]> {
    return (await http.put<SettingRow[]>('/api/admin/settings', { settings })).data;
  },

  async listAuditLogs(params: { module?: string; from?: string; to?: string; page?: number; size?: number }, signal?: AbortSignal): Promise<PageResponse<AuditLogRow>> {
    return (await http.get<PageResponse<AuditLogRow>>('/api/admin/audit-logs', { params, signal })).data;
  },

  async downloadExcel(url: string, params: Record<string, string | undefined>, filename: string): Promise<void> {
    const res = await http.get<Blob>(url, { params, responseType: 'blob' });
    const blobUrl = URL.createObjectURL(res.data);
    const link = document.createElement('a');
    link.href = blobUrl;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(blobUrl);
  },
};
