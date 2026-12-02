import { http } from '../http';
import type { AdvanceInput, Compensation, CompensationInput, CopyWeekResponse, EmployeeCreate, EmployeeDetail, EmployeeUpdate, LeaveRequest, ShiftTemplateInput, SwapRequest } from '../../types/admin-hr';
import type { AdminPayslipRow } from '../../types/admin';
import type { AdvancePage, AdvanceRequest } from '../../types/admin-hr';

export const hrService = {
  async sendPayslips(id: number): Promise<{ sentCount: number }> {
    return (await http.post<{ sentCount: number }>(`/api/admin/payrolls/${id}/payslips/send`)).data;
  },
  async listAdvanceRequests(page = 0, signal?: AbortSignal): Promise<AdvancePage> {
    return (await http.get<AdvancePage>('/api/admin/advance-requests', { params: { page, size: 20 }, signal })).data;
  },
  async approveAdvanceRequest(id: number, key: string): Promise<AdvanceRequest> {
    return (await http.post<AdvanceRequest>(`/api/admin/advance-requests/${id}/approve`, { fund: 'BANK' }, { idempotencyKey: key })).data;
  },
  async rejectAdvanceRequest(id: number, reason: string): Promise<AdvanceRequest> {
    return (await http.post<AdvanceRequest>(`/api/admin/advance-requests/${id}/reject`, { reason })).data;
  },
  async listEmployees(signal?: AbortSignal): Promise<EmployeeDetail[]> {
    return (await http.get<EmployeeDetail[]>('/api/admin/employees', { signal })).data;
  },
  async createEmployee(payload: EmployeeCreate): Promise<EmployeeDetail> {
    return (await http.post<EmployeeDetail>('/api/admin/employees', payload)).data;
  },
  async updateEmployee(id: number, payload: EmployeeUpdate): Promise<EmployeeDetail> {
    return (await http.put<EmployeeDetail>(`/api/admin/employees/${id}`, payload)).data;
  },
  async resetPassword(id: number): Promise<{ employeeId: number; temporaryPassword: string; mustChangePassword: boolean }> {
    return (await http.post(`/api/admin/employees/${id}/reset-password`)).data;
  },
  async listCompensations(id: number, signal?: AbortSignal): Promise<Compensation[]> {
    return (await http.get<Compensation[]>(`/api/admin/employees/${id}/compensations`, { signal })).data;
  },
  async addCompensation(id: number, payload: CompensationInput): Promise<Compensation> {
    return (await http.post<Compensation>(`/api/admin/employees/${id}/compensations`, payload)).data;
  },
  /** Chi tạm ứng: backend bắt buộc Idempotency-Key; thử lại sau lỗi phải dùng lại đúng key. */
  async createAdvance(id: number, payload: AdvanceInput, idempotencyKey: string): Promise<{ id: number; code: string; businessDate: string; createdAt: string }> {
    return (await http.post(`/api/admin/employees/${id}/advances`, payload, { idempotencyKey })).data;
  },
  async editAttendance(id: number, payload: { checkIn: string | null; checkOut: string | null; editReason: string }): Promise<void> {
    await http.patch(`/api/admin/attendances/${id}`, payload);
  },
  async approveOvertime(id: number, overtimeMinutes: number): Promise<void> {
    await http.post(`/api/admin/attendances/${id}/overtime`, { overtimeMinutes });
  },
  async updateTemplate(id: number, payload: ShiftTemplateInput): Promise<ShiftTemplateInput> {
    return (await http.put<ShiftTemplateInput>(`/api/admin/shift-templates/${id}`, payload)).data;
  },
  async deleteTemplate(id: number): Promise<void> {
    await http.delete(`/api/admin/shift-templates/${id}`);
  },
  async patchPayslip(id: number, payload: { bonus: number; incomeTax: number }): Promise<AdminPayslipRow> {
    return (await http.patch<AdminPayslipRow>(`/api/admin/payslips/${id}`, payload)).data;
  },
  async copyWeek(targetWeek: string): Promise<CopyWeekResponse> {
    return (await http.post<CopyWeekResponse>('/api/admin/schedule/copy-week', { targetWeek })).data;
  },
  async listLeaves(signal?: AbortSignal): Promise<LeaveRequest[]> {
    return (await http.get<LeaveRequest[]>('/api/admin/leaves', { params: { status: 'REQUESTED' }, signal })).data;
  },
  async listSwaps(signal?: AbortSignal): Promise<SwapRequest[]> {
    return (await http.get<SwapRequest[]>('/api/admin/swaps', { params: { status: 'ACCEPTED' }, signal })).data;
  },
  async decideLeave(id: number, decision: 'approve' | 'reject'): Promise<LeaveRequest> {
    return (await http.post<LeaveRequest>(`/api/admin/leaves/${id}/${decision}`)).data;
  },
  async decideSwap(id: number, decision: 'approve' | 'reject'): Promise<SwapRequest> {
    return (await http.post<SwapRequest>(`/api/admin/swaps/${id}/${decision}`)).data;
  },
};
