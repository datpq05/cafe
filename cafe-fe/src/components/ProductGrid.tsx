import type { Product, CartItem } from '../types';
import { ProductCard } from './ProductCard';

interface ProductGridProps {
  products: Product[];
  onSelectProduct: (product: Product) => void;
  onQuickAdd: (product: Product, e: React.MouseEvent) => void;
  cartItems: CartItem[];
}

export const ProductGrid: React.FC<ProductGridProps> = ({
  products,
  onSelectProduct,
  onQuickAdd,
  cartItems,
}) => {
  if (products.length === 0) {
    return (
      <div className="w-full py-16 text-center text-[#786C60] bg-white/50 rounded-3xl border border-dashed border-[#EFE5D8]">
        <p className="text-lg font-medium text-[#241C15]">No drinks or pastries found</p>
        <p className="text-sm mt-1">Try adjusting your search query or filter options.</p>
      </div>
    );
  }

  return (
    <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-3.5 sm:gap-5">
      {products.map((product) => {
        const isInCart = cartItems.some((item) => item.product.id === product.id);
        return (
          <ProductCard
            key={product.id}
            product={product}
            onSelectProduct={onSelectProduct}
            onQuickAdd={onQuickAdd}
            isInCart={isInCart}
          />
        );
      })}
    </div>
  );
};
