import { http } from '../http';
import type { PageResponse } from '../../types/api';
import type { CustomerDetail, CustomerReport, PaymentReview, Promotion, PromotionRequest, Reward, RewardInput, Tier, TierInput } from '../../types/admin-crm';
import type { EInvoiceRow } from '../../types/admin';

export const crmService = {
  async createPromotion(payload: PromotionRequest): Promise<Promotion> {
    return (await http.post<Promotion>('/api/admin/promotions', payload)).data;
  },
  async rewards(signal?: AbortSignal): Promise<Reward[]> {
    return (await http.get<Reward[]>('/api/admin/rewards', { signal })).data;
  },
  async createReward(payload: RewardInput): Promise<Reward> {
    return (await http.post<Reward>('/api/admin/rewards', payload)).data;
  },
  async updateReward(id: number, payload: RewardInput): Promise<Reward> {
    return (await http.put<Reward>(`/api/admin/rewards/${id}`, payload)).data;
  },
  async deleteReward(id: number): Promise<void> {
    await http.delete(`/api/admin/rewards/${id}`);
  },
  async tiers(signal?: AbortSignal): Promise<Tier[]> {
    return (await http.get<Tier[]>('/api/admin/tiers', { signal })).data;
  },
  async updateTiers(tiers: TierInput[]): Promise<Tier[]> {
    return (await http.put<Tier[]>('/api/admin/tiers', { tiers })).data;
  },
  async promotion(id: number, signal?: AbortSignal): Promise<Promotion> {
    return (await http.get<Promotion>(`/api/admin/promotions/${id}`, { signal })).data;
  },
  async updatePromotion(id: number, payload: Promotion): Promise<Promotion> {
    const { code, name, kind, value, rule, maxDiscount, minOrder, minTierId, forDineIn, forTakeaway, stackable, startsAt, endsAt, weekdays, timeFrom, timeTo, usageLimit, perCustomerLimit, active, productIds, categoryIds } = payload;
    const request = { code, name, kind, value, rule, maxDiscount, minOrder, minTierId, forDineIn, forTakeaway, stackable, startsAt, endsAt, weekdays, timeFrom, timeTo, usageLimit, perCustomerLimit, active, productIds, categoryIds };
    return (await http.put<Promotion>(`/api/admin/promotions/${id}`, request)).data;
  },
  async customerDetail(id: number, signal?: AbortSignal): Promise<CustomerDetail> {
    return (await http.get<CustomerDetail>(`/api/admin/customers/${id}`, { signal })).data;
  },
  async customerReport(signal?: AbortSignal): Promise<CustomerReport> {
    return (await http.get<CustomerReport>('/api/admin/reports/customers', { signal })).data;
  },
  async paymentReview(page: number, signal?: AbortSignal): Promise<PageResponse<PaymentReview>> {
    return (await http.get<PageResponse<PaymentReview>>('/api/admin/payments/review', { params: { page, size: 20 }, signal })).data;
  },
  async requestInvoice(id: number, payload: { buyerName?: string; buyerTaxCode?: string; buyerEmail?: string }): Promise<EInvoiceRow> {
    return (await http.post<EInvoiceRow>(`/api/admin/orders/${id}/einvoice`, payload)).data;
  },
};
