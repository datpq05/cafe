import React from 'react';
import { Star, Plus } from 'lucide-react';
import type { Product } from '../types';

interface ProductCardProps {
  product: Product;
  onSelectProduct: (product: Product) => void;
  onQuickAdd: (product: Product, e: React.MouseEvent) => void;
  isInCart?: boolean;
}

export const ProductCard: React.FC<ProductCardProps> = ({
  product,
  onSelectProduct,
  onQuickAdd,
  isInCart = false,
}) => {
  return (
    <div
      onClick={() => onSelectProduct(product)}
      className="group bg-white rounded-3xl p-3 sm:p-4 card-shadow hover:shadow-xl transition-all duration-300 flex flex-col justify-between cursor-pointer border border-[#EFE5D8]/50 hover:-translate-y-1 relative"
    >
      {/* Product Image & Badges */}
      <div>
        <div className="relative aspect-square w-full rounded-2xl overflow-hidden bg-[#F8F4EE]">
          <img
            src={product.image}
            alt={product.name}
            className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-500"
            loading="lazy"
          />

          {/* Badge top-left */}
          {product.badge === 'BEST' && (
            <div className="absolute top-2.5 left-2.5 bg-[#E07A2B] text-white text-[11px] font-bold px-2.5 py-1 rounded-full flex items-center gap-1 shadow-sm uppercase tracking-wider">
              <Star className="w-3 h-3 fill-current" />
              <span>BEST</span>
            </div>
          )}

          {product.badge === 'NEW' && (
            <div className="absolute top-2.5 left-2.5 bg-[#5C5249] text-white text-[11px] font-bold px-2.5 py-1 rounded-full shadow-sm uppercase tracking-wider">
              NEW
            </div>
          )}

          {product.badge === 'POPULAR' && (
            <div className="absolute top-2.5 left-2.5 bg-[#241C15] text-white text-[11px] font-bold px-2.5 py-1 rounded-full shadow-sm uppercase tracking-wider">
              POPULAR
            </div>
          )}
        </div>

        {/* Product Details */}
        <div className="mt-3 px-1">
          <h3 className="font-semibold text-base sm:text-lg text-[#241C15] line-clamp-1 group-hover:text-[#C2671A] transition-colors">
            {product.name}
          </h3>

          {/* Rating */}
          <div className="flex items-center gap-1 text-xs text-[#786C60] mt-1">
            <Star className="w-3.5 h-3.5 fill-[#E07A2B] text-[#E07A2B]" />
            <span className="font-medium text-[#241C15]">{product.rating}</span>
            <span>({product.reviewCount})</span>
          </div>
        </div>
      </div>

      {/* Price & Add Action */}
      <div className="mt-3 px-1 flex items-center justify-between">
        <span className="font-bold text-lg sm:text-xl text-[#241C15]">
          ${product.price.toFixed(2)}
        </span>

        <button
          onClick={(e) => {
            e.stopPropagation();
            onQuickAdd(product, e);
          }}
          className={`w-9 h-9 rounded-full flex items-center justify-center transition-all duration-200 shadow-sm active:scale-95 ${
            product.id === 'artisan-latte' || isInCart
              ? 'bg-[#241C15] text-[#FAF5EE] hover:bg-[#3D2E24]'
              : 'bg-[#F2E8DC] text-[#241C15] hover:bg-[#E2D4C3]'
          }`}
          aria-label={`Add ${product.name} to cart`}
        >
          <Plus className="w-5 h-5 stroke-[2.5]" />
        </button>
      </div>
    </div>
  );
};
