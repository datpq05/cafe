import { http } from './http';
import type { MeAttendanceItem, MePayslipItem, MeScheduleItem } from '../types/pos';

export const meService = {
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
