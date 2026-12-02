import type { AdminDashboardResponse } from './admin';

export type DashboardPeriod = 'TODAY' | 'WEEK' | 'MONTH';
export interface DashboardResponse extends AdminDashboardResponse {
  period: DashboardPeriod;
  from: string; to: string; previousFrom: string; previousTo: string;
  previousRevenue: number; revenueChangePercent: number | null;
  cancelledOrders: number; cancelledOrderValue: number;
  paymentRevenue: { method: string; provider: string | null; revenue: number }[];
}
