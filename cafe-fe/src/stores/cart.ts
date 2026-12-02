import { create } from 'zustand';
import type { CartLine } from '../types/menu';

export function lineKey(line: CartLine) {
  return JSON.stringify([line.productId, line.variantId, [...line.optionIds].sort((a, b) => a - b), line.notes]);
}
interface CartState {
  cartItems: CartLine[];
  add: (line: CartLine) => void;
  setQuantity: (key: string, quantity: number) => void;
  clear: () => void;
}
export const useCart = create<CartState>(set => ({
  cartItems: [],
  add: line => set(state => {
    if (!Number.isSafeInteger(line.quantity) || line.quantity < 1) return state;
    const key = lineKey(line);
    const existing = state.cartItems.find(item => lineKey(item) === key);
    if (!existing) return { cartItems: [...state.cartItems, line] };
    const quantity = existing.quantity + line.quantity;
    if (!Number.isSafeInteger(quantity)) return state;
    return { cartItems: state.cartItems.map(item => item === existing ? { ...item, quantity } : item) };
  }),
  setQuantity: (key, quantity) => set(state => {
    if (!Number.isSafeInteger(quantity) || quantity < 0) return state;
    if (!quantity) return { cartItems: state.cartItems.filter(item => lineKey(item) !== key) };
    return { cartItems: state.cartItems.map(item => lineKey(item) === key ? { ...item, quantity } : item) };
  }),
  clear: () => set({ cartItems: [] }),
}));
