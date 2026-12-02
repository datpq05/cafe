import { create } from 'zustand';
import type { CartLine } from '../types/menu';

const CART_STORAGE_KEY = 'artisan.customer.cart';

function readStoredCart(): CartLine[] {
  if (typeof window === 'undefined') return [];
  try {
    const raw = window.localStorage.getItem(CART_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as CartLine[]) : [];
  } catch {
    return [];
  }
}

function writeStoredCart(items: CartLine[]): void {
  if (typeof window === 'undefined') return;
  try {
    if (!items.length) {
      window.localStorage.removeItem(CART_STORAGE_KEY);
    } else {
      window.localStorage.setItem(CART_STORAGE_KEY, JSON.stringify(items));
    }
  } catch {
    // Bỏ qua khi không truy cập được localStorage
  }
}

export function lineKey(line: CartLine) {
  return JSON.stringify([line.productId, line.variantId, [...line.optionIds].sort((a, b) => a - b), line.notes]);
}

interface CartState {
  cartItems: CartLine[];
  add: (line: CartLine) => void;
  setQuantity: (key: string, quantity: number) => void;
  clear: () => void;
}

export const useCart = create<CartState>((set) => ({
  cartItems: readStoredCart(),
  add: (line) => set((state) => {
    if (!Number.isSafeInteger(line.quantity) || line.quantity < 1) return state;
    const key = lineKey(line);
    const existing = state.cartItems.find((item) => lineKey(item) === key);
    let next: CartLine[];
    if (!existing) {
      next = [...state.cartItems, line];
    } else {
      const quantity = existing.quantity + line.quantity;
      if (!Number.isSafeInteger(quantity)) return state;
      next = state.cartItems.map((item) => (item === existing ? { ...item, quantity } : item));
    }
    writeStoredCart(next);
    return { cartItems: next };
  }),
  setQuantity: (key, quantity) => set((state) => {
    if (!Number.isSafeInteger(quantity) || quantity < 0) return state;
    const next = !quantity
      ? state.cartItems.filter((item) => lineKey(item) !== key)
      : state.cartItems.map((item) => (lineKey(item) === key ? { ...item, quantity } : item));
    writeStoredCart(next);
    return { cartItems: next };
  }),
  clear: () => {
    writeStoredCart([]);
    set({ cartItems: [] });
  },
}));

if (typeof window !== 'undefined') {
  window.addEventListener('storage', (event) => {
    if (event.key === CART_STORAGE_KEY) {
      useCart.setState({ cartItems: readStoredCart() });
    }
  });
}
