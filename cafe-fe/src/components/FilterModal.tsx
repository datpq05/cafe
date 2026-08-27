import React from 'react';
import { X, Check } from 'lucide-react';

interface FilterModalProps {
  isOpen: boolean;
  onClose: () => void;
  sortBy: string;
  setSortBy: (sort: string) => void;
  maxPrice: number;
  setMaxPrice: (price: number) => void;
  minRating: number;
  setMinRating: (rating: number) => void;
  onReset: () => void;
}

export const FilterModal: React.FC<FilterModalProps> = ({
  isOpen,
  onClose,
  sortBy,
  setSortBy,
  maxPrice,
  setMaxPrice,
  minRating,
  setMinRating,
  onReset,
}) => {
  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-xs animate-fade-in">
      <div className="bg-[#FAF5EE] w-full max-w-md rounded-3xl p-6 shadow-2xl border border-[#EFE5D8] text-[#241C15] space-y-6">
        {/* Header */}
        <div className="flex items-center justify-between border-b border-[#EFE5D8] pb-4">
          <h3 className="font-bold text-lg font-serif">Filter & Sort</h3>
          <button
            onClick={onClose}
            className="w-8 h-8 rounded-full bg-[#F2E8DC] text-[#241C15] flex items-center justify-center hover:bg-[#E2D4C3]"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Sort Options */}
        <div className="space-y-2">
          <label className="font-semibold text-sm block">Sort By</label>
          <div className="grid grid-cols-2 gap-2">
            {[
              { id: 'popular', label: 'Popularity' },
              { id: 'rating', label: 'Top Rated' },
              { id: 'price-low', label: 'Price: Low to High' },
              { id: 'price-high', label: 'Price: High to Low' },
            ].map((option) => {
              const isSelected = sortBy === option.id;
              return (
                <button
                  key={option.id}
                  onClick={() => setSortBy(option.id)}
                  className={`p-2.5 rounded-xl text-xs font-semibold border transition-all text-left flex items-center justify-between ${
                    isSelected
                      ? 'border-[#241C15] bg-[#241C15] text-[#FAF5EE]'
                      : 'border-[#E2D4C3] bg-white text-[#241C15] hover:border-[#241C15]/40'
                  }`}
                >
                  <span>{option.label}</span>
                  {isSelected && <Check className="w-3.5 h-3.5" />}
                </button>
              );
            })}
          </div>
        </div>

        {/* Price Range Filter */}
        <div className="space-y-2">
          <div className="flex justify-between items-center text-sm font-semibold">
            <span>Max Price</span>
            <span className="text-[#C2671A]">${maxPrice.toFixed(2)}</span>
          </div>
          <input
            type="range"
            min="3"
            max="10"
            step="0.5"
            value={maxPrice}
            onChange={(e) => setMaxPrice(parseFloat(e.target.value))}
            className="w-full accent-[#241C15] cursor-pointer"
          />
          <div className="flex justify-between text-[11px] text-[#786C60]">
            <span>$3.00</span>
            <span>$10.00</span>
          </div>
        </div>

        {/* Rating Filter */}
        <div className="space-y-2">
          <label className="font-semibold text-sm block">Minimum Rating</label>
          <div className="flex gap-2">
            {[0, 4.5, 4.7, 4.8].map((rating) => (
              <button
                key={rating}
                onClick={() => setMinRating(rating)}
                className={`flex-1 py-2 rounded-xl text-xs font-bold border transition-all ${
                  minRating === rating
                    ? 'border-[#C2671A] bg-[#C2671A] text-white'
                    : 'border-[#E2D4C3] bg-white text-[#241C15]'
                }`}
              >
                {rating === 0 ? 'All' : `${rating}+ ⭐`}
              </button>
            ))}
          </div>
        </div>

        {/* Footer Actions */}
        <div className="flex items-center gap-3 pt-2">
          <button
            onClick={onReset}
            className="flex-1 py-3 rounded-full bg-[#F2E8DC] text-[#241C15] text-xs font-bold hover:bg-[#E2D4C3]"
          >
            Reset Filters
          </button>
          <button
            onClick={onClose}
            className="flex-1 py-3 rounded-full bg-[#241C15] text-[#FAF5EE] text-xs font-bold hover:bg-[#3D2E24]"
          >
            Apply Filters
          </button>
        </div>
      </div>
    </div>
  );
};
