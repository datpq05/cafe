import React from 'react';
import { CATEGORIES } from '../data/mockData';

interface CategoryTabsProps {
  selectedCategory: string;
  onSelectCategory: (categoryId: string) => void;
}

export const CategoryTabs: React.FC<CategoryTabsProps> = ({
  selectedCategory,
  onSelectCategory,
}) => {
  return (
    <div className="w-full overflow-x-auto no-scrollbar py-1 flex items-center gap-2.5 scroll-smooth">
      {CATEGORIES.map((cat) => {
        const isActive = selectedCategory === cat.id;
        return (
          <button
            key={cat.id}
            onClick={() => onSelectCategory(cat.id)}
            className={`px-5 py-2.5 rounded-full text-sm font-medium whitespace-nowrap transition-all duration-200 select-none ${
              isActive
                ? 'bg-[#241C15] text-[#FAF5EE] shadow-sm scale-[1.02]'
                : 'bg-[#F2E8DC]/90 text-[#4A3E34] hover:bg-[#E9DDD0] hover:text-[#241C15]'
            }`}
          >
            {cat.name}
          </button>
        );
      })}
    </div>
  );
};
