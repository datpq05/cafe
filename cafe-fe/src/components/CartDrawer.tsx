import React, { useState } from 'react';
import { X, Trash2, Plus, Minus, ShoppingBag, ArrowRight, CheckCircle2 } from 'lucide-react';
import type { CartItem } from '../types';

interface CartDrawerProps {
  isOpen: boolean;
  onClose: () => void;
  cartItems: CartItem[];
  onUpdateQuantity: (cartItemId: string, newQuantity: number) => void;
  onRemoveItem: (cartItemId: string) => void;
  onClearCart: () => void;
}

export const CartDrawer: React.FC<CartDrawerProps> = ({
  isOpen,
  onClose,
  cartItems,
  onUpdateQuantity,
  onRemoveItem,
  onClearCart,
}) => {
  const [orderType, setOrderType] = useState<'dine-in' | 'takeaway'>('dine-in');
  const [couponCode, setCouponCode] = useState<string>('');
  const [discount, setDiscount] = useState<number>(0);
  const [couponApplied, setCouponApplied] = useState<boolean>(false);
  const [isCheckoutSuccess, setIsCheckoutSuccess] = useState<boolean>(false);

  if (!isOpen) return null;

  const subtotal = cartItems.reduce((acc, item) => acc + item.itemTotalPrice, 0);
  const tax = subtotal * 0.08;
  const total = Math.max(0, subtotal + tax - discount);

  const handleApplyCoupon = (e: React.FormEvent) => {
    e.preventDefault();
    if (couponCode.toUpperCase() === 'ARTISAN10' || couponCode.toUpperCase() === 'WELCOME') {
      setDiscount(2.0);
      setCouponApplied(true);
    } else if (couponCode.trim()) {
      alert('Invalid Promo Code. Try "ARTISAN10" for $2 off!');
    }
  };

  const handleCheckout = () => {
    setIsCheckoutSuccess(true);
    setTimeout(() => {
      onClearCart();
      setIsCheckoutSuccess(false);
      onClose();
    }, 2500);
  };

  return (
    <div className="fixed inset-0 z-50 overflow-hidden bg-black/60 backdrop-blur-xs animate-fade-in">
      <div className="absolute inset-y-0 right-0 max-w-full flex pl-10">
        <div className="w-screen max-w-md bg-[#FAF5EE] shadow-2xl flex flex-col border-l border-[#EFE5D8]">
          {/* Header */}
          <div className="p-5 bg-white border-b border-[#EFE5D8] flex items-center justify-between">
            <div className="flex items-center gap-2.5">
              <div className="w-8 h-8 rounded-full bg-[#241C15] text-[#FAF5EE] flex items-center justify-center">
                <ShoppingBag className="w-4 h-4" />
              </div>
              <h2 className="text-xl font-bold text-[#241C15] font-serif">Your Order</h2>
            </div>
            <button
              onClick={onClose}
              className="w-8 h-8 rounded-full bg-[#F2E8DC] text-[#241C15] flex items-center justify-center hover:bg-[#E2D4C3] transition-colors"
            >
              <X className="w-4 h-4" />
            </button>
          </div>

          {/* Checkout Success Screen Overlay */}
          {isCheckoutSuccess ? (
            <div className="flex-1 p-8 flex flex-col items-center justify-center text-center animate-fade-in">
              <CheckCircle2 className="w-20 h-20 text-[#2E7D32] animate-bounce-subtle mb-4" />
              <h3 className="text-2xl font-bold text-[#241C15] font-serif">Order Confirmed!</h3>
              <p className="text-sm text-[#786C60] mt-2">
                Order <span className="font-bold text-[#241C15]">#ART-8942</span> has been sent to the kitchen.
              </p>
              <div className="mt-6 bg-white p-4 rounded-2xl border border-[#E2D4C3] text-left w-full text-xs space-y-1.5 text-[#241C15]">
                <div className="flex justify-between">
                  <span className="text-[#786C60]">Order Type:</span>
                  <span className="font-semibold capitalize">{orderType}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-[#786C60]">Estimated Time:</span>
                  <span className="font-semibold">~8 - 12 mins</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-[#786C60]">Status:</span>
                  <span className="text-[#C2671A] font-bold">Preparing...</span>
                </div>
              </div>
            </div>
          ) : (
            <>
              {/* Order Type Toggle: Dine-In vs Takeaway */}
              <div className="p-4 bg-[#F2E8DC]/60 border-b border-[#EFE5D8]">
                <div className="grid grid-cols-2 gap-2 bg-[#FAF5EE] p-1 rounded-2xl border border-[#E2D4C3]">
                  <button
                    onClick={() => setOrderType('dine-in')}
                    className={`py-2 rounded-xl text-xs font-bold transition-all ${
                      orderType === 'dine-in'
                        ? 'bg-[#241C15] text-white shadow-xs'
                        : 'text-[#786C60] hover:text-[#241C15]'
                    }`}
                  >
                    Dine-In
                  </button>
                  <button
                    onClick={() => setOrderType('takeaway')}
                    className={`py-2 rounded-xl text-xs font-bold transition-all ${
                      orderType === 'takeaway'
                        ? 'bg-[#241C15] text-white shadow-xs'
                        : 'text-[#786C60] hover:text-[#241C15]'
                    }`}
                  >
                    Takeaway
                  </button>
                </div>
              </div>

              {/* Cart Item List */}
              <div className="flex-1 overflow-y-auto p-4 space-y-3">
                {cartItems.length === 0 ? (
                  <div className="h-full flex flex-col items-center justify-center text-center text-[#786C60] py-12">
                    <ShoppingBag className="w-16 h-16 stroke-1 text-[#C2B2A3] mb-3" />
                    <p className="font-semibold text-base text-[#241C15]">Your cart is empty</p>
                    <p className="text-xs mt-1">Explore our drinks and pastries to get started!</p>
                  </div>
                ) : (
                  cartItems.map((item) => (
                    <div
                      key={item.cartItemId}
                      className="bg-white p-3 rounded-2xl border border-[#EFE5D8] flex gap-3 items-center shadow-xs"
                    >
                      <img
                        src={item.product.image}
                        alt={item.product.name}
                        className="w-16 h-16 rounded-xl object-cover bg-[#F8F4EE]"
                      />
                      <div className="flex-1 min-w-0">
                        <div className="flex items-start justify-between">
                          <h4 className="font-semibold text-sm text-[#241C15] truncate">
                            {item.product.name}
                          </h4>
                          <button
                            onClick={() => onRemoveItem(item.cartItemId)}
                            className="text-[#948477] hover:text-red-500 p-1"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>

                        {/* Options badge summary */}
                        <div className="text-[11px] text-[#786C60] mt-0.5 line-clamp-1">
                          {item.options.size?.name}
                          {item.options.sugar && ` • ${item.options.sugar}`}
                          {item.options.ice && ` • ${item.options.ice}`}
                          {item.options.toppings && item.options.toppings.length > 0 && (
                            ` + ${item.options.toppings.map((t) => t.name).join(', ')}`
                          )}
                        </div>

                        <div className="flex items-center justify-between mt-2">
                          <span className="font-bold text-sm text-[#241C15]">
                            ${item.itemTotalPrice.toFixed(2)}
                          </span>

                          <div className="flex items-center gap-2 bg-[#F2E8DC] rounded-full px-2 py-0.5 border border-[#E2D4C3]">
                            <button
                              onClick={() =>
                                onUpdateQuantity(item.cartItemId, item.quantity - 1)
                              }
                              className="text-[#241C15] hover:opacity-75"
                            >
                              <Minus className="w-3.5 h-3.5" />
                            </button>
                            <span className="text-xs font-bold text-[#241C15] min-w-[14px] text-center">
                              {item.quantity}
                            </span>
                            <button
                              onClick={() =>
                                onUpdateQuantity(item.cartItemId, item.quantity + 1)
                              }
                              className="text-[#241C15] hover:opacity-75"
                            >
                              <Plus className="w-3.5 h-3.5" />
                            </button>
                          </div>
                        </div>
                      </div>
                    </div>
                  ))
                )}
              </div>

              {/* Promo Code & Financial Summary */}
              {cartItems.length > 0 && (
                <div className="p-5 bg-white border-t border-[#EFE5D8] space-y-4">
                  {/* Coupon Input */}
                  <form onSubmit={handleApplyCoupon} className="flex gap-2">
                    <input
                      type="text"
                      value={couponCode}
                      onChange={(e) => setCouponCode(e.target.value)}
                      placeholder="Promo code (e.g. ARTISAN10)"
                      className="flex-1 px-3.5 py-2 rounded-xl bg-[#FAF5EE] border border-[#E2D4C3] text-xs text-[#241C15] uppercase placeholder:normal-case focus:outline-none focus:border-[#241C15]"
                    />
                    <button
                      type="submit"
                      className="bg-[#241C15] text-[#FAF5EE] text-xs font-semibold px-4 py-2 rounded-xl hover:bg-[#3D2E24] transition-colors"
                    >
                      Apply
                    </button>
                  </form>
                  {couponApplied && (
                    <p className="text-[11px] text-[#2E7D32] font-semibold">
                      ✓ Promo ARTISAN10 applied (-$2.00)
                    </p>
                  )}

                  {/* Calculations */}
                  <div className="space-y-1.5 text-xs text-[#786C60]">
                    <div className="flex justify-between">
                      <span>Subtotal</span>
                      <span className="font-semibold text-[#241C15]">${subtotal.toFixed(2)}</span>
                    </div>
                    {discount > 0 && (
                      <div className="flex justify-between text-[#2E7D32]">
                        <span>Discount</span>
                        <span className="font-semibold">-${discount.toFixed(2)}</span>
                      </div>
                    )}
                    <div className="flex justify-between">
                      <span>Tax (8%)</span>
                      <span className="font-semibold text-[#241C15]">${tax.toFixed(2)}</span>
                    </div>
                    <div className="flex justify-between text-base font-bold text-[#241C15] pt-2 border-t border-[#EFE5D8]">
                      <span>Total Amount</span>
                      <span className="text-[#C2671A]">${total.toFixed(2)}</span>
                    </div>
                  </div>

                  {/* Checkout Button */}
                  <button
                    onClick={handleCheckout}
                    className="w-full bg-[#241C15] text-[#FAF5EE] font-semibold text-sm py-3.5 rounded-full hover:bg-[#3D2E24] active:scale-[0.98] transition-all flex items-center justify-center gap-2 shadow-md"
                  >
                    <span>Place Order (${total.toFixed(2)})</span>
                    <ArrowRight className="w-4 h-4" />
                  </button>
                </div>
              )}
            </>
          )}
        </div>
      </div>
    </div>
  );
};
