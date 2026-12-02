import { http } from '../http';
import type { DashboardPeriod, DashboardResponse } from '../../types/admin-dashboard';

export const dashboardService = {
  async get(period: DashboardPeriod, signal?: AbortSignal) {
    return (await http.get<DashboardResponse>('/api/admin/dashboard', { params: { period }, signal })).data;
  },
};
