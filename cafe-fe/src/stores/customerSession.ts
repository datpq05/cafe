import { create } from 'zustand';
import type { CustomerLoginResponse, CustomerProfile, QrTableContext } from '../types/customer';

const CUSTOMER_SESSION_KEY = 'artisan.customer.session';
const QR_TABLE_KEY = 'artisan.customer.qrTable';
const LAST_GUEST_TOKEN_KEY = 'artisan.customer.lastGuestToken';
const PENDING_FAVORITE_KEY = 'artisan.customer.pendingFavorite';

function readJson<T>(storage: Storage | undefined, key: string): T | null {
  if (!storage) return null;
  try {
    const raw = storage.getItem(key);
    return raw ? (JSON.parse(raw) as T) : null;
  } catch {
    return null;
  }
}

function writeJson(storage: Storage | undefined, key: string, value: unknown): void {
  if (!storage) return;
  try {
    if (value === null || value === undefined) {
      storage.removeItem(key);
    } else {
      storage.setItem(key, JSON.stringify(value));
    }
  } catch {
    // Bỏ qua khi trình duyệt chặn storage
  }
}

function restoreCustomerSession(): CustomerLoginResponse | null {
  if (typeof window === 'undefined') return null;
  const saved = readJson<CustomerLoginResponse>(window.localStorage, CUSTOMER_SESSION_KEY);
  if (saved && saved.accessToken && Date.parse(saved.expiresAt) > Date.now()) {
    return saved;
  }
  writeJson(window.localStorage, CUSTOMER_SESSION_KEY, null);
  return null;
}

function leaveTrackingPage() {
  if (typeof window === 'undefined') return;
  if (/^\/(?:orders|pay)\/[^/]+\/?$/.test(window.location.pathname)) {
    window.history.replaceState(null, '', '/orders');
    window.dispatchEvent(new PopStateEvent('popstate'));
  }
}

interface CustomerSessionState {
  session: CustomerLoginResponse | null;
  qrTable: QrTableContext | null;
  lastGuestToken: string | null;
  pendingFavoriteProductId: number | null;
  login: (res: CustomerLoginResponse) => void;
  updateProfile: (customer: CustomerProfile) => void;
  logout: () => void;
  setQrTable: (table: QrTableContext | null) => void;
  setLastGuestToken: (token: string | null) => void;
  setPendingFavorite: (productId: number | null) => void;
}

export const useCustomerSession = create<CustomerSessionState>((set, get) => ({
  session: restoreCustomerSession(),
  qrTable: typeof window !== 'undefined' ? readJson<QrTableContext>(window.sessionStorage, QR_TABLE_KEY) : null,
  lastGuestToken: typeof window !== 'undefined' ? readJson<string>(window.localStorage, LAST_GUEST_TOKEN_KEY) : null,
  pendingFavoriteProductId: typeof window !== 'undefined' ? readJson<number>(window.sessionStorage, PENDING_FAVORITE_KEY) : null,
  login: (session) => {
    if (get().session && get().session?.customer.id !== session.customer.id) {
      leaveTrackingPage();
      get().setLastGuestToken(null);
    }
    if (typeof window !== 'undefined') writeJson(window.localStorage, CUSTOMER_SESSION_KEY, session);
    set({ session });
  },
  updateProfile: (customer) => {
    const cur = get().session;
    if (!cur) return;
    const next = { ...cur, customer };
    if (typeof window !== 'undefined') writeJson(window.localStorage, CUSTOMER_SESSION_KEY, next);
    set({ session: next });
  },
  logout: () => {
    if (get().session) leaveTrackingPage();
    get().setLastGuestToken(null);
    if (typeof window !== 'undefined') writeJson(window.localStorage, CUSTOMER_SESSION_KEY, null);
    set({ session: null });
  },
  setQrTable: (qrTable) => {
    if (typeof window !== 'undefined') writeJson(window.sessionStorage, QR_TABLE_KEY, qrTable);
    set({ qrTable });
  },
  setLastGuestToken: (lastGuestToken) => {
    if (typeof window !== 'undefined') writeJson(window.localStorage, LAST_GUEST_TOKEN_KEY, lastGuestToken);
    set({ lastGuestToken });
  },
  setPendingFavorite: (pendingFavoriteProductId) => {
    if (typeof window !== 'undefined') writeJson(window.sessionStorage, PENDING_FAVORITE_KEY, pendingFavoriteProductId);
    set({ pendingFavoriteProductId });
  },
}));
