import { create } from 'zustand';
import type { CartItem } from '../types';

// TODO(T010, plan §47–53): lưu mã size và tùy chọn; lấy tổng cuối từ máy chủ.
interface CartState {
  cartItems: CartItem[];
  setCartItems: (items: CartItem[]) => void;
}

export const useCart = create<CartState>((set) => ({
  cartItems: [],
  setCartItems: (cartItems) => set({ cartItems }),
}));
