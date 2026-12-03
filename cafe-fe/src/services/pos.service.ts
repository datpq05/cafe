import { http } from './http';
import type { PageResponse } from '../types/api';
import type { CustomerProfile, OrderChannel, OrderItemRequest, RegistrationSentResponse, VnpayCreateResponse } from '../types/customer';
import type {
  ApprovalResponse,
  CashShiftResponse,
  InvoiceResponse,
  InvoiceSummaryResponse,
  KitchenOrderResponse,
  PaymentMethod,
  PaymentResponse,
  PosApplyPromotionRequest,
  PosAvailablePromotion,
  PosCustomerCreateRequest,
  PosUpdateItemRequest,
  PosOrderResponse,
  PosQuoteRequest,
  PosQuoteResponse,
  ReservationResponse,
  SplitOrderResponse,
  TableStatusResponse,
} from '../types/pos';

export const posService = {
  async quote(payload: PosQuoteRequest, signal?: AbortSignal): Promise<PosQuoteResponse> {
    return (await http.post<PosQuoteResponse>('/api/public/quote', payload, { signal })).data;
  },
  async searchCustomers(q?: string, signal?: AbortSignal): Promise<CustomerProfile[]> {
    return (await http.get<CustomerProfile[]>('/api/pos/customers', { params: { q }, signal })).data;
  },

  async createCustomer(payload: PosCustomerCreateRequest): Promise<CustomerProfile> {
    return (await http.post<CustomerProfile>('/api/pos/customers', payload)).data;
  },

  async updateCustomerEmail(id: number, email: string): Promise<CustomerProfile> {
    return (await http.put<CustomerProfile>(`/api/pos/customers/${id}/email`, { email })).data;
  },

  async resendCustomerActivation(id: number): Promise<RegistrationSentResponse> {
    return (await http.post<RegistrationSentResponse>(`/api/pos/customers/${id}/activation/resend`)).data;
  },

  async verifyCustomerActivationAtCounter(id: number, code: string): Promise<RegistrationSentResponse> {
    return (await http.post<RegistrationSentResponse>(`/api/pos/customers/${id}/activation/verify`, { code })).data;
  },

  async attachCustomer(orderId: number, customerId: number | null): Promise<PosOrderResponse> {
    return (await http.put<PosOrderResponse>(`/api/pos/orders/${orderId}/customer`, { customerId })).data;
  },

  async redeemPoints(orderId: number, points: number): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${orderId}/points`, { points })).data;
  },

  async applyVoucher(orderId: number, code: string): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${orderId}/voucher`, { code })).data;
  },

  async availablePromotions(orderId: number, signal?: AbortSignal): Promise<PosAvailablePromotion[]> {
    return (await http.get<PosAvailablePromotion[]>(`/api/pos/orders/${orderId}/promotions/available`, { signal })).data;
  },

  async applyPromotion(orderId: number, payload: PosApplyPromotionRequest = {}): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${orderId}/promotion`, payload)).data;
  },

  async applyBenefits(orderId: number, payload: { promotionCode?: string; promotionId?: number; automaticPromotion?: boolean; points?: number; voucherCode?: string }): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${orderId}/benefits`, payload)).data;
  },

  async removePromotion(orderId: number, promotionId?: number): Promise<PosOrderResponse> {
    return (await http.delete<PosOrderResponse>(`/api/pos/orders/${orderId}/promotion`, { params: { promotionId } })).data;
  },

  async addItems(orderId: number, items: OrderItemRequest[], key: string): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${orderId}/items`, { items }, { headers: { 'Idempotency-Key': key } })).data;
  },

  async updateItem(orderId: number, itemId: number, payload: PosUpdateItemRequest): Promise<PosOrderResponse> {
    return (await http.patch<PosOrderResponse>(`/api/pos/orders/${orderId}/items/${itemId}`, payload)).data;
  },

  async removeItem(orderId: number, itemId: number): Promise<PosOrderResponse> {
    return (await http.delete<PosOrderResponse>(`/api/pos/orders/${orderId}/items/${itemId}`)).data;
  },

  async cancelItem(orderId: number, itemId: number, payload: { reason: string; approvalToken?: string }): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${orderId}/items/${itemId}/cancel`, payload)).data;
  },

  async startKitchenItem(orderId: number, itemId: number): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${orderId}/items/${itemId}/start`)).data;
  },

  async currentCashShift(register = 'POS-1', signal?: AbortSignal): Promise<CashShiftResponse | null> {
    const res = await http.get<CashShiftResponse>('/api/pos/cash-shifts/current', { params: { register }, signal });
    return res.data ?? null;
  },

  async openCashShift(payload: { register?: string; openingCash: number; clockIn?: boolean }): Promise<CashShiftResponse> {
    return (await http.post<CashShiftResponse>('/api/pos/cash-shifts', payload)).data;
  },

  async closeCashShift(
    id: number,
    payload: { countedCash: number; reason?: string; leftForNext?: number; handedTo?: number },
    idempotencyKey: string,
  ): Promise<CashShiftResponse> {
    return (await http.post<CashShiftResponse>(`/api/pos/cash-shifts/${id}/close`, payload, { idempotencyKey })).data;
  },

  async approveCashShift(id: number): Promise<CashShiftResponse> {
    return (await http.post<CashShiftResponse>(`/api/pos/cash-shifts/${id}/approve`)).data;
  },

  async listOrders(params?: { status?: string; channel?: string; from?: string; to?: string; page?: number; size?: number }, signal?: AbortSignal): Promise<PageResponse<PosOrderResponse>> {
    return (await http.get<PageResponse<PosOrderResponse>>('/api/pos/orders', { params, signal })).data;
  },

  async getOrder(id: number, signal?: AbortSignal): Promise<PosOrderResponse> {
    return (await http.get<PosOrderResponse>(`/api/pos/orders/${id}`, { signal })).data;
  },

  async createOrder(
    payload: {
      channel: OrderChannel;
      tableId?: number;
      customerId?: number;
      guestName?: string;
      guestPhone?: string;
      note?: string;
      items: OrderItemRequest[];
    },
    idempotencyKey: string,
  ): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>('/api/pos/orders', payload, { idempotencyKey })).data;
  },

  async confirmOrder(id: number): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${id}/confirm`)).data;
  },

  async completeOrder(id: number): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${id}/complete`)).data;
  },

  async cancelOrder(id: number, payload: { reason: string; approvalToken?: string }): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${id}/cancel`, payload)).data;
  },

  async moveTable(orderId: number, tableId: number): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${orderId}/move`, { tableId })).data;
  },

  async splitOrder(
    orderId: number,
    payload: { itemIds?: number[]; parts?: { itemId: number; quantity: number }[] },
  ): Promise<SplitOrderResponse> {
    return (await http.post<SplitOrderResponse>(`/api/pos/orders/${orderId}/split`, payload)).data;
  },

  async mergeOrders(targetOrderId: number, fromOrderId: number): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${targetOrderId}/merge`, { fromOrderId })).data;
  },

  async payOrder(
    orderId: number,
    payload: { method: PaymentMethod; amount: number; tendered?: number; register?: string },
    idempotencyKey: string,
  ): Promise<PaymentResponse> {
    return (await http.post<PaymentResponse>(`/api/pos/orders/${orderId}/payments`, payload, { idempotencyKey })).data;
  },

  async createVnpay(
    orderId: number,
    register = 'POS-1',
    idempotencyKey: string,
    amount?: number,
  ): Promise<VnpayCreateResponse> {
    return (await http.post<VnpayCreateResponse>(
      `/api/pos/orders/${orderId}/vnpay`,
      amount != null ? { register, amount } : { register },
      { idempotencyKey },
    )).data;
  },

  async createMomo(
    orderId: number,
    register = 'POS-1',
    idempotencyKey: string,
    amount?: number,
  ): Promise<VnpayCreateResponse> {
    return (await http.post<VnpayCreateResponse>(
      `/api/pos/orders/${orderId}/momo`,
      amount != null ? { register, amount } : { register },
      { idempotencyKey },
    )).data;
  },

  async cancelPayment(paymentId: number): Promise<PaymentResponse> {
    return (await http.post<PaymentResponse>(`/api/pos/payments/${paymentId}/cancel`)).data;
  },

  async refundPayment(
    paymentId: number,
    payload: { amount: number; reason: string; method: PaymentMethod; approvalToken?: string },
    idempotencyKey: string,
  ): Promise<unknown> {
    return (await http.post(`/api/pos/payments/${paymentId}/refunds`, payload, { idempotencyKey })).data;
  },

  async addManualDiscount(
    orderId: number,
    payload: { amount: number; reason: string; approvalToken?: string },
  ): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${orderId}/discounts/manual`, payload)).data;
  },

  async removeManualDiscount(orderId: number): Promise<PosOrderResponse> {
    return (await http.delete<PosOrderResponse>(`/api/pos/orders/${orderId}/discounts/manual`)).data;
  },

  async approvePin(payload: { employeeCode: string; pin: string; permission: string; target: string }): Promise<ApprovalResponse> {
    return (await http.post<ApprovalResponse>('/api/pos/approvals', payload)).data;
  },

  async kitchenQueue(station?: string, signal?: AbortSignal): Promise<KitchenOrderResponse[]> {
    return (await http.get<KitchenOrderResponse[]>('/api/pos/kitchen', {
      params: station && station !== 'ALL' ? { station } : undefined,
      signal,
    })).data;
  },

  async startKitchenOrder(orderId: number): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${orderId}/start`)).data;
  },

  async readyKitchenOrder(orderId: number): Promise<PosOrderResponse> {
    return (await http.post<PosOrderResponse>(`/api/pos/orders/${orderId}/ready`)).data;
  },

  async tables(signal?: AbortSignal): Promise<TableStatusResponse[]> {
    return (await http.get<TableStatusResponse[]>('/api/pos/tables', { signal })).data;
  },

  async cleanTable(tableId: number): Promise<void> {
    await http.post(`/api/pos/tables/${tableId}/clean`);
  },

  async reservations(signal?: AbortSignal): Promise<ReservationResponse[]> {
    return (await http.get<ReservationResponse[]>('/api/pos/reservations', { signal })).data;
  },

  async createReservation(payload: {
    tableId: number;
    guestName: string;
    guestPhone?: string;
    guests: number;
    startsAt: string;
    endsAt: string;
  }): Promise<ReservationResponse> {
    return (await http.post<ReservationResponse>('/api/pos/reservations', payload)).data;
  },

  async updateReservation(id: number, status: 'SEATED' | 'CANCELLED' | 'NO_SHOW'): Promise<ReservationResponse> {
    return (await http.patch<ReservationResponse>(`/api/pos/reservations/${id}`, { status })).data;
  },

  async listInvoices(params?: { q?: string; date?: string; page?: number; size?: number }, signal?: AbortSignal): Promise<PageResponse<InvoiceSummaryResponse>> {
    return (await http.get<PageResponse<InvoiceSummaryResponse>>('/api/pos/invoices', { params, signal })).data;
  },

  async getInvoice(orderId: number, signal?: AbortSignal): Promise<InvoiceResponse> {
    return (await http.get<InvoiceResponse>(`/api/pos/orders/${orderId}/invoice`, { signal })).data;
  },

  async requestEInvoice(orderId: number, payload?: { buyerName?: string; buyerTaxCode?: string; buyerEmail?: string }): Promise<unknown> {
    return (await http.post(`/api/pos/orders/${orderId}/einvoice`, payload ?? {})).data;
  },
};
