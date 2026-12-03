import { ApiRequestError, http } from './http';
import { useCustomerSession } from '../stores/customerSession';
import type {
  CustomerLoginResponse,
  CustomerLoyaltyResponse,
  CustomerNotification,
  CustomerOrderResponse,
  CustomerProfile,
  CustomerRegistrationRequest,
  RegistrationSentResponse,
  FavoriteProduct,
  OtpSentResponse,
  PointsHistoryEntry,
  ProductReviewResponse,
  RewardItem,
  VoucherItem,
} from '../types/customer';

function authHeaders(): Record<string, string> {
  const token = useCustomerSession.getState().session?.accessToken;
  return token ? { Authorization: `Bearer ${token}` } : {};
}

async function withCustomerAuth<T>(run: (headers: Record<string, string>) => Promise<T>): Promise<T> {
  try {
    return await run(authHeaders());
  } catch (err) {
    if (err instanceof ApiRequestError && err.status === 401) {
      useCustomerSession.getState().logout();
    }
    throw err;
  }
}

export const customerService = {
  async register(payload: CustomerRegistrationRequest): Promise<RegistrationSentResponse> {
    return (await http.post<RegistrationSentResponse>('/api/customer/auth/register', payload)).data;
  },

  async verifyRegistration(phone: string, email: string, code: string): Promise<CustomerLoginResponse> {
    return (await http.post<CustomerLoginResponse>('/api/customer/auth/register/verify', { phone, email, code })).data;
  },

  async activate(phone: string, code: string, password: string): Promise<CustomerLoginResponse> {
    return (await http.post<CustomerLoginResponse>('/api/customer/auth/activate', { phone, code, password })).data;
  },
  async activateLink(phone: string, token: string, password: string): Promise<CustomerLoginResponse> {
    return (await http.post<CustomerLoginResponse>('/api/customer/auth/activate-link', { phone, token, password })).data;
  },
  async requestOtp(phone: string, purpose: 'LOGIN' | 'RESET_PASSWORD' = 'LOGIN'): Promise<OtpSentResponse> {
    return (await http.post<OtpSentResponse>('/api/customer/auth/otp', { phone: phone.trim(), purpose })).data;
  },

  async verifyOtp(phone: string, otp: string, fullName?: string): Promise<CustomerLoginResponse> {
    return (await http.post<CustomerLoginResponse>('/api/customer/auth/otp/verify', {
      phone: phone.trim(),
      otp: otp.trim(),
      fullName: fullName?.trim() || undefined,
    })).data;
  },

  async loginWithPassword(phone: string, password: string): Promise<CustomerLoginResponse> {
    return (await http.post<CustomerLoginResponse>('/api/customer/auth/login', {
      phone: phone.trim(),
      password,
    })).data;
  },

  async resetPassword(phone: string, otp: string, newPassword: string): Promise<void> {
    await http.post('/api/customer/auth/password/reset', { phone: phone.trim(), otp: otp.trim(), newPassword });
  },

  me(signal?: AbortSignal): Promise<CustomerProfile> {
    return withCustomerAuth(async (headers) =>
      (await http.get<CustomerProfile>('/api/customer/me', { headers, signal })).data);
  },

  updateMe(payload: {
    fullName: string;
    phone?: string | null;
    email?: string | null;
    avatarUrl?: string | null;
    birthday?: string | null;
    address?: string | null;
    taxCode?: string | null;
    companyName?: string | null;
    invoiceEmail?: string | null;
  }): Promise<CustomerProfile> {
    return withCustomerAuth(async (headers) =>
      (await http.patch<CustomerProfile>('/api/customer/me', payload, { headers })).data);
  },

  changePassword(currentPassword: string | undefined, newPassword: string): Promise<void> {
    return withCustomerAuth(async (headers) => {
      await http.put('/api/customer/me/password', { currentPassword, newPassword }, { headers });
    });
  },

  myOrders(signal?: AbortSignal): Promise<CustomerOrderResponse[]> {
    return withCustomerAuth(async (headers) =>
      (await http.get<CustomerOrderResponse[]>('/api/customer/orders', { headers, signal })).data);
  },

  myOrder(id: number, signal?: AbortSignal): Promise<CustomerOrderResponse> {
    return withCustomerAuth(async (headers) =>
      (await http.get<CustomerOrderResponse>(`/api/customer/orders/${id}`, { headers, signal })).data);
  },

  claimOrder(guestToken: string): Promise<CustomerOrderResponse> {
    return withCustomerAuth(async (headers) =>
      (await http.post<CustomerOrderResponse>('/api/customer/orders/claim', { guestToken }, { headers })).data);
  },

  reorder(orderId: number): Promise<CustomerOrderResponse> {
    return withCustomerAuth(async (headers) =>
      (await http.post<CustomerOrderResponse>(`/api/customer/orders/${orderId}/reorder`, undefined, { headers })).data);
  },

  loyalty(signal?: AbortSignal): Promise<CustomerLoyaltyResponse> {
    return withCustomerAuth(async (headers) =>
      (await http.get<CustomerLoyaltyResponse>('/api/customer/loyalty', { headers, signal })).data);
  },

  pointsHistory(signal?: AbortSignal): Promise<PointsHistoryEntry[]> {
    return withCustomerAuth(async (headers) =>
      (await http.get<PointsHistoryEntry[]>('/api/customer/loyalty/history', { headers, signal })).data);
  },

  rewards(signal?: AbortSignal): Promise<RewardItem[]> {
    return withCustomerAuth(async (headers) =>
      (await http.get<RewardItem[]>('/api/customer/rewards', { headers, signal })).data);
  },

  redeemReward(rewardId: number): Promise<VoucherItem> {
    return withCustomerAuth(async (headers) =>
      (await http.post<VoucherItem>(`/api/customer/rewards/${rewardId}/redeem`, undefined, { headers })).data);
  },

  vouchers(signal?: AbortSignal): Promise<VoucherItem[]> {
    return withCustomerAuth(async (headers) =>
      (await http.get<VoucherItem[]>('/api/customer/vouchers', { headers, signal })).data);
  },

  favorites(signal?: AbortSignal): Promise<FavoriteProduct[]> {
    return withCustomerAuth(async (headers) =>
      (await http.get<FavoriteProduct[]>('/api/customer/favorites', { headers, signal })).data);
  },

  addFavorite(productId: number): Promise<void> {
    return withCustomerAuth(async (headers) => {
      await http.put(`/api/customer/favorites/${productId}`, undefined, { headers });
    });
  },

  removeFavorite(productId: number): Promise<void> {
    return withCustomerAuth(async (headers) => {
      await http.delete(`/api/customer/favorites/${productId}`, { headers });
    });
  },

  notifications(signal?: AbortSignal): Promise<CustomerNotification[]> {
    return withCustomerAuth(async (headers) =>
      (await http.get<CustomerNotification[]>('/api/customer/notifications', { headers, signal })).data);
  },

  markNotificationsRead(notificationId?: number): Promise<void> {
    return withCustomerAuth(async (headers) => {
      await http.post('/api/customer/notifications/read', notificationId ? { notificationId } : {}, { headers });
    });
  },

  createReview(payload: {
    orderId: number;
    productId: number;
    rating: number;
    comment?: string;
  }): Promise<ProductReviewResponse> {
    return withCustomerAuth(async (headers) =>
      (await http.post<ProductReviewResponse>('/api/customer/reviews', payload, { headers })).data);
  },
};
