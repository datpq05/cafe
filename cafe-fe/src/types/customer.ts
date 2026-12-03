export type OrderChannel = 'DINE_IN' | 'TAKEAWAY';
export type OrderSource = 'POS' | 'WEB' | 'QR';
export type OrderStatus = 'PENDING' | 'CONFIRMED' | 'PREPARING' | 'READY' | 'COMPLETED' | 'CANCELLED';
export type PaymentStatus = 'UNPAID' | 'PENDING' | 'PAID' | 'FAILED' | 'REFUNDED';
export type KitchenStatus = 'QUEUED' | 'PREPARING' | 'READY' | 'SERVED' | 'CANCELLED';

export interface PublicTableResponse {
  code: string;
  area: string;
}

export interface OrderItemRequest {
  variantId: number;
  quantity: number;
  note?: string;
  optionValueIds: number[];
}

export interface PublicCreateOrderRequest {
  channel: OrderChannel;
  qrToken?: string;
  pickupAt?: string;
  guestName?: string;
  guestPhone?: string;
  note?: string;
  expectedTotal?: number;
  items: OrderItemRequest[];
}

export interface PublicOrderItemOptionResponse {
  name: string;
  price: number;
}

export interface PublicOrderItemResponse {
  productName: string;
  variantName: string;
  quantity: number;
  basePrice: number;
  optionsPrice: number;
  lineTotal: number;
  kitchenStatus: KitchenStatus;
  note: string | null;
  options: PublicOrderItemOptionResponse[];
}

export interface PublicOrderResponse {
  guestToken: string;
  code: string;
  channel: OrderChannel;
  source: OrderSource;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  tableCode: string | null;
  queueNumber: number | null;
  ordersAhead: number;
  pickupAt: string | null;
  cupName?: string | null;
  estimatedWaitMinutes?: number;
  estimatedPoints?: number;
  timeline?: { status: OrderStatus; changedAt: string }[];
  subtotal: number;
  discountAmount: number;
  total: number;
  createdAt: string;
  items: PublicOrderItemResponse[];
}

export interface PublicQueueResponse {
  serving: number[];
  preparing: number[];
  servingDetails?: { queueNumber: number; itemNames: string[] }[];
}

export type PaymentProvider = 'VNPAY' | 'MOMO';

export interface PaymentGatewayOption {
  provider: PaymentProvider;
  name: string;
  minAmount: number;
  maxAmount: number;
}

export interface VnpayCreateResponse {
  paymentId: number;
  orderId: number;
  orderCode: string;
  txnRef: string;
  amount: number;
  paymentUrl: string;
  expiresAt: string;
  provider?: PaymentProvider;
  qrCodeUrl?: string | null;
  deeplink?: string | null;
}

export interface OtpSentResponse {
  sent: boolean;
  expiresInSeconds: number;
}

export interface CustomerProfile {
  id: number;
  fullName: string;
  phone: string | null;
  email: string | null;
  avatarUrl: string | null;
  birthday: string | null;
  address: string | null;
  taxCode: string | null;
  companyName: string | null;
  invoiceEmail?: string | null;
  unreadNotificationCount?: number;
  pointsBalance: number;
  totalSpent: number;
  tierCode: string;
  tierName: string;
  tierDiscountPercent: number;
  active: boolean;
  hasPassword: boolean;
  activatedAt?: string | null;
  emailVerifiedAt?: string | null;
  activated?: boolean;
  registeredByStaff?: boolean;
  activationEmailSent?: boolean;
}

export interface CustomerRegistrationRequest {
  phone: string;
  fullName: string;
  email: string;
  password: string;
}

export interface RegistrationSentResponse extends OtpSentResponse {
  maskedEmail: string;
}

export interface CustomerLoginResponse {
  accessToken: string;
  expiresAt: string;
  customer: CustomerProfile;
}

export interface CustomerOrderItemOptionResponse {
  optionValueId: number | null;
  name: string;
  price: number;
}

export interface CustomerOrderItemResponse {
  id: number;
  variantId: number;
  productName: string;
  variantName: string;
  station: string;
  quantity: number;
  basePrice: number;
  optionsPrice: number;
  lineTotal: number;
  kitchenStatus: KitchenStatus;
  note: string | null;
  options: CustomerOrderItemOptionResponse[];
}

export interface CustomerOrderResponse {
  pointsDiscount?: number | null;
  id: number;
  guestToken?: string | null;
  cupName?: string | null;
  pickupAt?: string | null;
  code: string;
  channel: OrderChannel;
  source: OrderSource;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  tableId: number | null;
  tableCode: string | null;
  queueNumber: number | null;
  customerId: number | null;
  guestName: string | null;
  subtotal: number;
  discountAmount: number;
  total: number;
  createdAt: string;
  completedAt: string | null;
  note: string | null;
  items: CustomerOrderItemResponse[];
}

export interface MembershipTier {
  id: number;
  code: string;
  name: string;
  minSpent: number;
  discountPercent: number;
}

export interface CustomerLoyaltyResponse {
  pointsBalance: number;
  totalSpent: number;
  currentTier: MembershipTier;
  nextTier: MembershipTier | null;
  amountToNextTier: number;
  tierQualificationBasis?: string;
  tierProgressPercent?: number;
  cheapestRewardPoints?: number | null;
  pointsToCheapestReward?: number | null;
}

export interface PointsHistoryEntry {
  id: number;
  customerId: number;
  orderId: number | null;
  orderCode: string | null;
  kind: 'EARN' | 'REDEEM_ORDER' | 'REDEEM_REWARD' | 'ADJUST' | 'REVERSE';
  points: number;
  reason: string | null;
  createdAt: string;
}

export interface RewardItem {
  id: number;
  name: string;
  kind: string;
  pointsCost: number;
  value: number | null;
  validDays: number;
  active: boolean;
}

export interface VoucherItem {
  id: number;
  rewardId: number;
  rewardName: string;
  rewardKind: string;
  rewardValue: number | null;
  code: string;
  expiresAt: string;
  usedOrderId: number | null;
  usedAt: string | null;
  createdAt: string;
}

export interface FavoriteProduct {
  productId: number;
  sku: string;
  name: string;
  imageUrl: string | null;
  status: 'ACTIVE' | 'SOLD_OUT' | 'INACTIVE';
  createdAt: string;
}

export interface CustomerNotification {
  id: number;
  kind: string;
  title: string;
  body: string;
  link: string | null;
  readAt: string | null;
  createdAt: string;
}

export interface ProductReviewResponse {
  id: number;
  productId: number;
  customerId: number;
  orderId: number;
  rating: number;
  comment: string | null;
  createdAt: string;
}

export interface QrTableContext {
  qrToken: string;
  code: string;
  area: string;
}
