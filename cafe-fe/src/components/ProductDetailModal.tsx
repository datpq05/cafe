import React, { useState } from 'react';
import { X, Minus, Plus, Star, Check } from 'lucide-react';
import type { Product, ProductOption } from '../types';

interface ProductDetailModalProps {
  product: Product | null;
  onClose: () => void;
  onAddToCart: (
    product: Product,
    quantity: number,
    selectedSize?: ProductOption,
    selectedSugar?: string,
    selectedIce?: string,
    selectedToppings?: ProductOption[],
    notes?: string
  ) => void;
}

export const ProductDetailModal: React.FC<ProductDetailModalProps> = ({
  product,
  onClose,
  onAddToCart,
}) => {
  if (!product) return null;

  return (
    <ProductDetailModalContent
      key={product.id}
      product={product}
      onClose={onClose}
      onAddToCart={onAddToCart}
    />
  );
};

interface ProductDetailModalContentProps extends Omit<ProductDetailModalProps, 'product'> {
  product: Product;
}

const ProductDetailModalContent: React.FC<ProductDetailModalContentProps> = ({
  product,
  onClose,
  onAddToCart,
}) => {
  const defaultSize = product.options?.sizes?.[0];
  const [selectedSize, setSelectedSize] = useState<ProductOption | undefined>(defaultSize);
  const [selectedSugar, setSelectedSugar] = useState<string>(
    product.options?.sugarLevels?.[2] || '50%'
  );
  const [selectedIce, setSelectedIce] = useState<string>(
    product.options?.iceLevels?.[2] || 'Normal'
  );
  const [selectedToppings, setSelectedToppings] = useState<ProductOption[]>([]);
  const [quantity, setQuantity] = useState<number>(1);
  const [notes, setNotes] = useState<string>('');

  const toggleTopping = (topping: ProductOption) => {
    if (selectedToppings.some((t) => t.name === topping.name)) {
      setSelectedToppings(selectedToppings.filter((t) => t.name !== topping.name));
    } else {
      setSelectedToppings([...selectedToppings, topping]);
    }
  };

  // Calculate realtime total price
  const basePrice = product.price;
  const sizePrice = selectedSize ? selectedSize.price : 0;
  const toppingsPrice = selectedToppings.reduce((sum, t) => sum + t.price, 0);
  const unitPrice = basePrice + sizePrice + toppingsPrice;
  const totalPrice = unitPrice * quantity;

  return (
    <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center p-0 sm:p-4 bg-black/60 backdrop-blur-xs animate-fade-in">
      <div className="bg-[#FAF5EE] w-full max-w-lg rounded-t-3xl sm:rounded-3xl max-h-[90vh] flex flex-col overflow-hidden shadow-2xl border border-[#EFE5D8]">
        {/* Modal Header & Image */}
        <div className="relative aspect-video w-full bg-[#241C15]">
          <img
            src={product.image}
            alt={product.name}
            className="w-full h-full object-cover"
          />
          <div className="absolute inset-0 bg-gradient-to-t from-black/70 via-black/20 to-transparent" />
          
          <button
            onClick={onClose}
            className="absolute top-4 right-4 w-9 h-9 rounded-full bg-black/50 text-white flex items-center justify-center hover:bg-black/70 transition-colors"
          >
            <X className="w-5 h-5" />
          </button>

          <div className="absolute bottom-4 left-4 right-4 text-white">
            <h2 className="text-2xl font-bold font-serif">{product.name}</h2>
            <div className="flex items-center gap-2 text-xs text-white/80 mt-1">
              <span className="flex items-center gap-1 bg-white/20 backdrop-blur-xs px-2 py-0.5 rounded-full font-medium">
                <Star className="w-3 h-3 fill-amber-400 text-amber-400" />
                {product.rating} ({product.reviewCount})
              </span>
              <span>•</span>
              <span className="capitalize">{product.category}</span>
            </div>
          </div>
        </div>

        {/* Scrollable Customization Options */}
        <div className="p-5 overflow-y-auto space-y-6 flex-1 text-[#241C15]">
          <p className="text-sm text-[#786C60] leading-relaxed">{product.description}</p>

          {/* Size Option */}
          {product.options?.sizes && (
            <div>
              <h3 className="font-semibold text-sm text-[#241C15] mb-2.5 flex justify-between">
                <span>Select Size</span>
                <span className="text-xs text-[#786C60] font-normal">Required</span>
              </h3>
              <div className="grid grid-cols-3 gap-2.5">
                {product.options.sizes.map((size) => {
                  const isSelected = selectedSize?.name === size.name;
                  return (
                    <button
                      key={size.name}
                      onClick={() => setSelectedSize(size)}
                      className={`p-3 rounded-2xl text-xs font-semibold border text-center transition-all ${
                        isSelected
                          ? 'border-[#241C15] bg-[#241C15] text-[#FAF5EE] shadow-sm'
                          : 'border-[#E2D4C3] bg-white text-[#241C15] hover:border-[#241C15]/40'
                      }`}
                    >
                      <div>{size.name}</div>
                      <div className="text-[11px] opacity-80 mt-0.5">
                        {size.price > 0 ? `+$${size.price.toFixed(2)}` : 'Included'}
                      </div>
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          {/* Sugar Level */}
          {product.options?.sugarLevels && (
            <div>
              <h3 className="font-semibold text-sm text-[#241C15] mb-2.5">Sugar Level</h3>
              <div className="flex flex-wrap gap-2">
                {product.options.sugarLevels.map((sugar) => {
                  const isSelected = selectedSugar === sugar;
                  return (
                    <button
                      key={sugar}
                      onClick={() => setSelectedSugar(sugar)}
                      className={`px-4 py-2 rounded-full text-xs font-medium border transition-all ${
                        isSelected
                          ? 'border-[#C2671A] bg-[#C2671A] text-white'
                          : 'border-[#E2D4C3] bg-white text-[#241C15] hover:border-[#C2671A]/50'
                      }`}
                    >
                      {sugar}
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          {/* Ice Level */}
          {product.options?.iceLevels && (
            <div>
              <h3 className="font-semibold text-sm text-[#241C15] mb-2.5">Ice Level</h3>
              <div className="flex flex-wrap gap-2">
                {product.options.iceLevels.map((ice) => {
                  const isSelected = selectedIce === ice;
                  return (
                    <button
                      key={ice}
                      onClick={() => setSelectedIce(ice)}
                      className={`px-4 py-2 rounded-full text-xs font-medium border transition-all ${
                        isSelected
                          ? 'border-[#C2671A] bg-[#C2671A] text-white'
                          : 'border-[#E2D4C3] bg-white text-[#241C15] hover:border-[#C2671A]/50'
                      }`}
                    >
                      {ice}
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          {/* Toppings */}
          {product.options?.toppings && (
            <div>
              <h3 className="font-semibold text-sm text-[#241C15] mb-2.5">Extra Toppings</h3>
              <div className="space-y-2">
                {product.options.toppings.map((topping) => {
                  const isChecked = selectedToppings.some((t) => t.name === topping.name);
                  return (
                    <div
                      key={topping.name}
                      onClick={() => toggleTopping(topping)}
                      className={`flex items-center justify-between p-3 rounded-2xl border cursor-pointer transition-all ${
                        isChecked
                          ? 'border-[#241C15] bg-[#F2E8DC]/80'
                          : 'border-[#E2D4C3] bg-white hover:border-[#241C15]/40'
                      }`}
                    >
                      <span className="text-xs font-medium text-[#241C15]">{topping.name}</span>
                      <div className="flex items-center gap-2">
                        <span className="text-xs text-[#786C60] font-semibold">
                          +${topping.price.toFixed(2)}
                        </span>
                        <div
                          className={`w-5 h-5 rounded-full flex items-center justify-center border ${
                            isChecked
                              ? 'bg-[#241C15] border-[#241C15] text-white'
                              : 'border-[#948477] bg-white'
                          }`}
                        >
                          {isChecked && <Check className="w-3.5 h-3.5" />}
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          {/* Special Instructions Note */}
          <div>
            <h3 className="font-semibold text-sm text-[#241C15] mb-2">Special Request</h3>
            <input
              type="text"
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="e.g. Less sweet, extra hot, oat milk..."
              className="w-full px-4 py-2.5 rounded-2xl bg-white border border-[#E2D4C3] text-xs text-[#241C15] placeholder-[#948477] focus:outline-none focus:border-[#241C15]"
            />
          </div>
        </div>

        {/* Modal Bottom Footer: Quantity & Add Button */}
        <div className="p-4 bg-white border-t border-[#EFE5D8] flex items-center justify-between gap-4">
          {/* Quantity selector */}
          <div className="flex items-center gap-3 bg-[#F2E8DC] rounded-full p-1.5 border border-[#E2D4C3]">
            <button
              onClick={() => setQuantity(Math.max(1, quantity - 1))}
              className="w-8 h-8 rounded-full bg-white text-[#241C15] flex items-center justify-center hover:bg-[#FAF5EE] shadow-xs"
            >
              <Minus className="w-4 h-4" />
            </button>
            <span className="font-bold text-sm text-[#241C15] w-6 text-center">{quantity}</span>
            <button
              onClick={() => setQuantity(quantity + 1)}
              className="w-8 h-8 rounded-full bg-white text-[#241C15] flex items-center justify-center hover:bg-[#FAF5EE] shadow-xs"
            >
              <Plus className="w-4 h-4" />
            </button>
          </div>

          {/* Add to Cart Submit Button */}
          <button
            onClick={() => {
              onAddToCart(
                product,
                quantity,
                selectedSize,
                selectedSugar,
                selectedIce,
                selectedToppings,
                notes
              );
              onClose();
            }}
            className="flex-1 bg-[#241C15] text-[#FAF5EE] font-semibold text-sm py-3 px-5 rounded-full hover:bg-[#3D2E24] active:scale-[0.98] transition-all flex items-center justify-between shadow-md"
          >
            <span>Add to Order</span>
            <span>${totalPrice.toFixed(2)}</span>
          </button>
        </div>
      </div>
    </div>
  );
};
