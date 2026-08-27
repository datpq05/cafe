import React from 'react';
import { Search, SlidersHorizontal } from 'lucide-react';

interface SearchAndFilterProps {
  searchQuery: string;
  setSearchQuery: (query: string) => void;
  onOpenFilter: () => void;
  isFilterActive?: boolean;
}

export const SearchAndFilter: React.FC<SearchAndFilterProps> = ({
  searchQuery,
  setSearchQuery,
  onOpenFilter,
  isFilterActive = false,
}) => {
  return (
    <div className="flex items-center gap-3 w-full">
      {/* Search Input Container */}
      <div className="relative flex-1">
        <div className="absolute inset-y-0 left-0 pl-4 flex items-center pointer-events-none text-[#786C60]">
          <Search className="w-5 h-5" />
        </div>
        <input
          type="text"
          value={searchQuery}
          onChange={(e) => setSearchQuery(e.target.value)}
          placeholder="Search menu..."
          className="w-full pl-11 pr-4 py-3 bg-[#F2E8DC]/80 hover:bg-[#F2E8DC] focus:bg-[#FAF5EE] text-[#241C15] placeholder-[#948477] text-base font-normal rounded-full transition-all border border-transparent focus:border-[#241C15]/20 focus:outline-none focus:ring-4 focus:ring-[#241C15]/5 shadow-xs"
        />
        {searchQuery && (
          <button
            onClick={() => setSearchQuery('')}
            className="absolute inset-y-0 right-0 pr-4 flex items-center text-xs text-[#948477] hover:text-[#241C15]"
          >
            Clear
          </button>
        )}
      </div>

      {/* Filter Button */}
      <button
        onClick={onOpenFilter}
        className={`w-12 h-12 rounded-full flex items-center justify-center transition-all ${
          isFilterActive
            ? 'bg-[#241C15] text-[#FAF5EE] shadow-md'
            : 'bg-[#F2E8DC] text-[#241C15] hover:bg-[#E9DDD0] focus:ring-2 focus:ring-[#241C15]/20'
        }`}
        aria-label="Filter Options"
      >
        <SlidersHorizontal className="w-5 h-5 stroke-[2]" />
      </button>
    </div>
  );
};
