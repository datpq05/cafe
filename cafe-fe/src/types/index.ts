export interface ProductOption {
  name: string;
  price: number;
}

export interface Product {
  id: string;
  name: string;
  description: string;
  price: number;
  category: string;
  rating: number;
  reviewCount: number;
  image: string;
  badge?: 'BEST' | 'NEW' | 'POPULAR' | null;
  inStock: boolean;
  options?: {
    sizes?: ProductOption[];
    sugarLevels?: string[];
    iceLevels?: string[];
    toppings?: ProductOption[];
  };
}

export interface CartItemOption {
  size?: ProductOption;
  sugar?: string;
  ice?: string;
  toppings?: ProductOption[];
  notes?: string;
}

export interface CartItem {
  cartItemId: string;
  product: Product;
  quantity: number;
  options: CartItemOption;
  itemTotalPrice: number;
}

export type ActiveTab = 'home' | 'menu' | 'orders' | 'loyalty' | 'profile';
