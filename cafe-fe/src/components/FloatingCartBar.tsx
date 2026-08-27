import React from 'react';
import { ChevronRight } from 'lucide-react';
import type { CartItem } from '../types';

interface FloatingCartBarProps {
  cartItems: CartItem[];
  onOpenCart: () => void;
}

export const FloatingCartBar: React.FC<FloatingCartBarProps> = ({
  cartItems,
  onOpenCart,
}) => {
  const totalCount = cartItems.reduce((acc, item) => acc + item.quantity, 0);
  const totalPrice = cartItems.reduce((acc, item) => acc + item.itemTotalPrice, 0);

  if (totalCount === 0) return null;

  return (
    <div className="fixed bottom-20 md:bottom-6 left-4 right-4 max-w-md mx-auto z-40 animate-bounce-subtle">
      <button
        onClick={onOpenCart}
        className="w-full bg-[#241C15] text-[#FAF5EE] rounded-full py-3.5 px-5 flex items-center justify-between floating-cart-shadow hover:bg-[#32271E] active:scale-[0.98] transition-all duration-200 border border-white/10"
      >
        {/* Left: Badge & View Cart */}
        <div className="flex items-center gap-3">
          <span className="w-7 h-7 rounded-full bg-[#D97706] text-white font-bold text-sm flex items-center justify-center shadow-xs">
            {totalCount}
          </span>
          <span className="font-semibold text-base tracking-wide">View Cart</span>
        </div>

        {/* Right: Price & Chevron */}
        <div className="flex items-center gap-2">
          <span className="font-bold text-lg sm:text-xl tracking-tight">
            ${totalPrice.toFixed(2)}
          </span>
          <ChevronRight className="w-5 h-5 text-[#FAF5EE]/80" strokeWidth={2.5} />
        </div>
      </button>
    </div>
  );
};
