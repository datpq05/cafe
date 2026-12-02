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
  optionGroups?: MenuOptionGroup[];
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
  optionLabels?: string[];
}

export interface MenuOptionGroup {
  id: number;
  name: string;
  kind: 'SUGAR' | 'ICE' | 'TEMPERATURE' | 'TOPPING' | 'OTHER';
  required: boolean;
  minSelect: number;
  maxSelect: number;
  values: {
    id: number; groupId: number; name: string; price: number;
    available: boolean; displayOrder: number; default?: boolean; isDefault?: boolean;
  }[];
}
export interface CartQuoteRequest {
  channel: 'TAKEAWAY' | 'DINE_IN';
  items: { variantId: number; quantity: number; optionValueIds: number[]; note?: string }[];
  promotionCode?: string;
  points?: number;
}
export interface CartQuote {
  items: { variantId: number; quantity: number; unitPrice: number; lineTotal: number }[];
  subtotal: number;
  promotionDiscount: number;
  pointsDiscount: number;
  total: number;
  warnings: string[];
}
