import { afterEach, expect, it } from 'vitest';
import { lineKey, useCart } from './cart';

const line = { productId: 1, variantId: 2, optionIds: [3, 4], quantity: 1, notes: '' };
afterEach(() => useCart.getState().clear());

it('gộp dòng trùng kể cả khác thứ tự tùy chọn, tách khi khác ghi chú', () => {
  const { add } = useCart.getState();
  add(line); add({ ...line, optionIds: [4, 3], quantity: 2 }); add({ ...line, notes: 'Ít đá' });
  expect(useCart.getState().cartItems.map(item => item.quantity)).toEqual([3, 1]);
});
it('setQuantity đổi, xóa khi 0 và bỏ qua giá trị sai', () => {
  useCart.getState().add(line);
  const key = lineKey(line);
  useCart.getState().setQuantity(key, 5);
  expect(useCart.getState().cartItems[0].quantity).toBe(5);
  useCart.getState().setQuantity(key, -1); useCart.getState().setQuantity(key, 1.5);
  expect(useCart.getState().cartItems[0].quantity).toBe(5);
  useCart.getState().setQuantity(key, 0);
  expect(useCart.getState().cartItems).toEqual([]);
});
