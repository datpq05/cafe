import { expect, it } from 'vitest';
import { estimateLine, estimateCart } from './estimate';
import type { MenuProduct } from '../../types/menu';

const product: MenuProduct = {
  id: 1, sku: 'A1', name: 'Trà', categoryId: 1, categoryName: 'Trà', status: 'ACTIVE',
  description: null, imageUrl: null, badge: null, variants: [{ id: 7, name: 'Nhỏ', price: 25000 }],
};
const line = { productId: 1, variantId: 7, optionIds: [], quantity: 2, notes: '' };
it('tính giá theo đúng cỡ và số lượng, cộng các dòng bằng số nguyên VND', () => {
  expect(estimateLine(line, product)).toBe(50000);
  expect(estimateCart([50000, 35000])).toBe(85000);
  expect(estimateCart([])).toBe(0);
});
it('không báo giá cho món hoặc lựa chọn không còn hợp lệ', () => {
  expect(estimateLine(line, undefined)).toBeNull();
  expect(estimateLine(line, { ...product, status: 'SOLD_OUT' })).toBeNull();
  for (const patch of [{ productId: 3 }, { variantId: 99 }, { optionIds: [42] }, { quantity: 0 }, { quantity: 1.1 }]) {
    expect(estimateLine({ ...line, ...patch }, product)).toBeNull();
  }
  expect(estimateCart([50000, null])).toBeNull();
});
it('không làm tròn hoặc tràn số khi tính tạm tính', () => {
  for (const price of [0.5, -1, Number.MAX_SAFE_INTEGER]) {
    expect(estimateLine(line, { ...product, variants: [{ ...product.variants[0], price }] })).toBeNull();
  }
  expect(estimateCart([Number.MAX_SAFE_INTEGER, 1])).toBeNull();
});
