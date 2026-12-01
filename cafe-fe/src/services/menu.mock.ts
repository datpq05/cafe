import type { MenuService } from './menu.service';
import type { MenuCategory, MenuProduct } from '../types/menu';
import { ApiRequestError } from './http';

const categories: MenuCategory[] = [
  { id: 1, name: 'Cà phê', description: null, imageUrl: null },
  { id: 2, name: 'Trà', description: null, imageUrl: null },
];
const products: MenuProduct[] = [
  { id: 1, sku: 'DEMO-BX', name: 'Bạc xỉu', categoryId: 1, categoryName: 'Cà phê',
    description: 'Cà phê sữa pha đậm vị sữa.', imageUrl: null, badge: null, status: 'ACTIVE',
    variants: [{ id: 11, name: 'Nhỏ', price: 35000 }, { id: 12, name: 'Lớn', price: 42000 }] },
  { id: 2, sku: 'DEMO-TD', name: 'Trà đào', categoryId: 2, categoryName: 'Trà',
    description: null, imageUrl: null, badge: null, status: 'SOLD_OUT', variants: [{ id: 21, name: 'Vừa', price: 40000 }] },
];
function checkSignal(signal?: AbortSignal) {
  if (signal?.aborted) throw new ApiRequestError({ code: 'ABORTED', status: 0, message: '', isAborted: true });
}
export const mockMenu: MenuService = {
  async categories(signal) {
    checkSignal(signal);
    return categories;
  },
  async products({ categoryId, q = '', page = 0, size = 20 }, signal) {
    checkSignal(signal);
    const matches = products.filter(item => (!categoryId || item.categoryId === categoryId)
      && item.name.toLowerCase().includes(q.trim().toLowerCase()));
    page = Math.max(0, page);
    size = Math.max(1, Math.min(size, 100));
    return { items: matches.slice(page * size, (page + 1) * size), page, size, total: matches.length };
  },
  async product(id, signal) {
    checkSignal(signal);
    const item = products.find(product => product.id === id);
    if (!item) throw new ApiRequestError({ status: 404, code: 'NOT_FOUND', message: 'Không tìm thấy món' });
    return item;
  },
};
