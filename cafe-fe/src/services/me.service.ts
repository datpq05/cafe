import { http } from './http';
import type { MeAttendanceItem, MePayslipItem, MeScheduleItem, MySwapRequest } from '../types/pos';
import type { AdvancePage, AdvanceRequest } from '../types/admin-hr';

export const meService = {
  async advanceRequests(page = 0, signal?: AbortSignal): Promise<AdvancePage> {
    return (await http.get<AdvancePage>('/api/me/advance-requests', { params: { page, size: 20 }, signal })).data;
  },
  async createAdvanceRequest(payload: { amount: number; reason: string }): Promise<AdvanceRequest> {
    return (await http.post<AdvanceRequest>('/api/me/advance-requests', payload)).data;
  },
  async changePassword(payload: { currentPassword: string; newPassword: string }): Promise<void> {
    await http.put('/api/me/password', payload);
  },

  async setPin(pin: string): Promise<void> {
    await http.put('/api/me/pin', { pin });
  },

  async schedule(week?: string, signal?: AbortSignal): Promise<MeScheduleItem[]> {
    return (await http.get<MeScheduleItem[]>('/api/me/schedule', { params: week ? { week } : undefined, signal })).data;
  },

  async attendances(signal?: AbortSignal): Promise<MeAttendanceItem[]> {
    return (await http.get<MeAttendanceItem[]>('/api/me/attendances', { signal })).data;
  },

  async checkIn(): Promise<MeAttendanceItem> {
    return (await http.post<MeAttendanceItem>('/api/me/check-in', {})).data;
  },

  async checkOut(): Promise<MeAttendanceItem> {
    return (await http.post<MeAttendanceItem>('/api/me/check-out')).data;
  },

  async createSwap(payload: { assignmentId: number; targetEmployeeId?: number; reason?: string }): Promise<unknown> {
    return (await http.post('/api/me/swaps', payload)).data;
  },

  async swaps(signal?: AbortSignal): Promise<MySwapRequest[]> {
    return (await http.get<MySwapRequest[]>('/api/me/swaps', { signal })).data;
  },

  async respondToSwap(id: number, action: 'accept' | 'decline' | 'cancel'): Promise<void> {
    await http.post(`/api/me/swaps/${id}/${action}`);
  },

  async createLeave(payload: { fromDate: string; toDate: string; kind: 'PAID' | 'UNPAID' | 'SICK'; reason?: string }): Promise<unknown> {
    return (await http.post('/api/me/leaves', payload)).data;
  },

  async payslips(signal?: AbortSignal): Promise<MePayslipItem[]> {
    return (await http.get<MePayslipItem[]>('/api/me/payslips', { signal })).data;
  },

  async confirmPayslip(id: number): Promise<MePayslipItem> {
    return (await http.post<MePayslipItem>(`/api/me/payslips/${id}/confirm`)).data;
  },
};
