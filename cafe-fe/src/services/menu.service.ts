import { http } from './http';
import type { PageResponse } from '../types/api';
import type { MenuCategory, MenuProduct, ProductFilters } from '../types/menu';

export interface MenuService {
  categories(signal?: AbortSignal): Promise<MenuCategory[]>;
  products(filters: ProductFilters, signal?: AbortSignal): Promise<PageResponse<MenuProduct>>;
  product(id: number, signal?: AbortSignal): Promise<MenuProduct>;
}
export const httpMenu: MenuService = {
  async categories(signal) {
    return (await http.get<MenuCategory[]>('/api/menu/categories', { signal })).data;
  },
  async products(params, signal) {
    return (await http.get<PageResponse<MenuProduct>>('/api/menu/products', { params, signal })).data;
  },
  async product(id, signal) {
    return (await http.get<MenuProduct>(`/api/menu/products/${id}`, { signal })).data;
  },
};
const mockMenu: MenuService = {
  categories: async signal => (await import('./menu.mock')).mockMenu.categories(signal),
  products: async (filters, signal) => (await import('./menu.mock')).mockMenu.products(filters, signal),
  product: async (id, signal) => (await import('./menu.mock')).mockMenu.product(id, signal),
};
export const menuService = import.meta.env.DEV && import.meta.env.VITE_USE_MOCK === 'true' ? mockMenu : httpMenu;
