export interface MenuCategory {
  id: number;
  name: string;
  description: string | null;
  imageUrl: string | null;
}
export interface MenuVariant {
  id: number;
  name: string;
  price: number;
}
export interface MenuProduct {
  id: number;
  sku: string;
  name: string;
  description: string | null;
  imageUrl: string | null;
  badge: string | null;
  status: 'ACTIVE' | 'SOLD_OUT' | 'INACTIVE';
  availableForSale?: boolean;
  categoryId: number;
  categoryName: string;
  variants: MenuVariant[];
}
export interface ProductFilters {
  categoryId?: number;
  q?: string;
  page?: number;
  size?: number;
}
export interface CartLine {
  productId: number;
  variantId: number;
  optionIds: number[];
  quantity: number;
  notes: string;
}
