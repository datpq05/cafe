import { http } from './http';
import { useCustomerSession } from '../stores/customerSession';
import type { CartQuote, CartQuoteRequest } from '../types/menu';
import type {
  PaymentGatewayOption,
  PublicCreateOrderRequest,
  PublicOrderResponse,
  PublicQueueResponse,
  PublicTableResponse,
  VnpayCreateResponse,
} from '../types/customer';

function optionalCustomerHeaders(): Record<string, string> | undefined {
  const token = useCustomerSession.getState().session?.accessToken;
  return token ? { Authorization: `Bearer ${token}` } : undefined;
}

export const publicOrderService = {
  async quote(payload: CartQuoteRequest, signal?: AbortSignal): Promise<CartQuote> {
    return (await http.post<CartQuote>('/api/public/quote', payload, {
      signal, headers: optionalCustomerHeaders(),
    })).data;
  },
  async lookupTable(qrToken: string, signal?: AbortSignal): Promise<PublicTableResponse> {
    return (await http.get<PublicTableResponse>(`/api/public/tables/${encodeURIComponent(qrToken)}`, { signal })).data;
  },

  async createOrder(payload: PublicCreateOrderRequest & { promotionCode?: string; points?: number; cupName?: string }, idempotencyKey: string): Promise<PublicOrderResponse> {
    return (await http.post<PublicOrderResponse>('/api/public/orders', payload, {
      idempotencyKey,
      headers: optionalCustomerHeaders(),
    })).data;
  },

  async trackOrder(guestToken: string, signal?: AbortSignal): Promise<PublicOrderResponse> {
    return (await http.get<PublicOrderResponse>(`/api/public/orders/${encodeURIComponent(guestToken)}`, { signal })).data;
  },

  async addItems(guestToken: string, items: PublicCreateOrderRequest['items'], idempotencyKey: string): Promise<PublicOrderResponse> {
    return (await http.post<PublicOrderResponse>(`/api/public/orders/${encodeURIComponent(guestToken)}/items`, { items }, {
      idempotencyKey,
    })).data;
  },

  async applyPromotion(guestToken: string, code: string): Promise<PublicOrderResponse> {
    return (await http.post<PublicOrderResponse>(
      `/api/public/orders/${encodeURIComponent(guestToken)}/promotion`,
      { code: code.trim() },
      { headers: optionalCustomerHeaders() },
    )).data;
  },

  async removePromotion(guestToken: string): Promise<PublicOrderResponse> {
    return (await http.delete<PublicOrderResponse>(
      `/api/public/orders/${encodeURIComponent(guestToken)}/promotion`,
      { headers: optionalCustomerHeaders() },
    )).data;
  },

  async redeemPoints(guestToken: string, points: number): Promise<PublicOrderResponse> {
    return (await http.post<PublicOrderResponse>(
      `/api/public/orders/${encodeURIComponent(guestToken)}/points`,
      { points },
      { headers: optionalCustomerHeaders() },
    )).data;
  },

  async applyVoucher(guestToken: string, code: string): Promise<PublicOrderResponse> {
    return (await http.post<PublicOrderResponse>(
      `/api/public/orders/${encodeURIComponent(guestToken)}/voucher`,
      { code: code.trim() },
      { headers: optionalCustomerHeaders() },
    )).data;
  },

  async listPaymentGateways(signal?: AbortSignal): Promise<PaymentGatewayOption[]> {
    return (await http.get<PaymentGatewayOption[]>('/api/public/payment-gateways', { signal })).data;
  },

  async createVnpay(guestToken: string, idempotencyKey: string): Promise<VnpayCreateResponse> {
    return (await http.post<VnpayCreateResponse>(
      `/api/public/orders/${encodeURIComponent(guestToken)}/vnpay`,
      undefined,
      { idempotencyKey },
    )).data;
  },

  async createMomo(guestToken: string, idempotencyKey: string): Promise<VnpayCreateResponse> {
    return (await http.post<VnpayCreateResponse>(
      `/api/public/orders/${encodeURIComponent(guestToken)}/momo`,
      undefined,
      { idempotencyKey },
    )).data;
  },

  async queue(signal?: AbortSignal): Promise<PublicQueueResponse> {
    return (await http.get<PublicQueueResponse>('/api/public/queue', { signal })).data;
  },
};
