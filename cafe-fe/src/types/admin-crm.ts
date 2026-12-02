export interface CustomerDetail {
  customer: { id: number; fullName: string; phone: string | null; email: string | null; address: string | null; tierName: string; pointsBalance: number; totalSpent: number };
  pointsHistory: { id: number; orderCode: string | null; points: number; reason: string | null; createdAt: string }[];
  recentOrders: { id: number; code: string; total: number; createdAt: string }[];
}

export interface CustomerReport {
  totalCustomers: number;
  returningCustomers: number;
  totalPointsBalance: number;
  rows: { customerId: number; fullName: string; phone: string | null; tierName: string; orderCount: number; totalSpent: number; periodSpent: number; pointsBalance: number; lastOrderAt: string | null }[];
}

export interface PaymentReview {
  id: number;
  provider: string;
  kind: string;
  txnRef: string | null;
  paymentId: number | null;
  signatureValid: boolean;
  responseCode: string | null;
  outcome: string;
  payload: Record<string, unknown>;
  createdAt: string;
}

export interface Promotion {
  id: number;
  code: string | null;
  name: string;
  kind: 'PERCENT' | 'FIXED' | 'BUY_X_GET_Y' | 'FREE_TOPPING' | 'FREE_DRINK' | 'COMBO';
  value: number | null;
  rule: Record<string, unknown>;
  maxDiscount: number | null;
  minOrder: number;
  minTierId: number | null;
  forDineIn: boolean;
  forTakeaway: boolean;
  stackable: boolean;
  startsAt: string;
  endsAt: string;
  weekdays: number[] | null;
  timeFrom: string | null;
  timeTo: string | null;
  usageLimit: number | null;
  perCustomerLimit: number | null;
  active: boolean;
  productIds: number[];
  categoryIds: number[];
  usedCount: number;
  createdAt: string;
  updatedAt: string;
}

export type PromotionRequest = Pick<Promotion, 'name' | 'kind' | 'value' | 'startsAt' | 'endsAt' | 'minOrder'> & {
  code?: string | null;
  rule?: Record<string, unknown>;
  active?: boolean;
  forDineIn?: boolean;
  forTakeaway?: boolean;
  stackable?: boolean;
};

export type RewardKind = 'VOUCHER' | 'DISCOUNT' | 'FREE_DRINK' | 'FREE_TOPPING';
export interface RewardInput {
  name: string;
  kind: RewardKind;
  pointsCost: number;
  value: number | null;
  validDays: number;
  active: boolean;
}
export interface Reward extends RewardInput { id: number }
export interface TierInput { code: string; name: string; minSpent: number; discountPercent: number }
export interface Tier extends TierInput { id: number }
