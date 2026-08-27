import React from 'react';
import { Coffee, ShoppingBag, User } from 'lucide-react';
import type { ActiveTab } from '../types';

interface HeaderProps {
  cartCount: number;
  onOpenCart: () => void;
  activeTab: ActiveTab;
  setActiveTab: (tab: ActiveTab) => void;
}

export const Header: React.FC<HeaderProps> = ({
  cartCount,
  onOpenCart,
  activeTab,
  setActiveTab,
}) => {
  return (
    <header className="sticky top-0 z-30 bg-[#FAF5EE]/95 backdrop-blur-md px-4 py-3 sm:px-8 border-b border-[#EFE5D8]/60 transition-all">
      <div className="max-w-6xl mx-auto flex items-center justify-between">
        {/* Brand Logo */}
        <div 
          className="flex items-center gap-2.5 cursor-pointer select-none group"
          onClick={() => setActiveTab('home')}
        >
          <div className="w-10 h-10 rounded-full bg-[#241C15] flex items-center justify-center text-[#FAF5EE] shadow-md group-hover:scale-105 transition-transform">
            <Coffee className="w-5 h-5 text-[#FAF5EE]" strokeWidth={2.2} />
          </div>
          <span className="font-bold text-2xl tracking-widest text-[#241C15] font-serif">
            ARTISAN
          </span>
        </div>

        {/* Desktop Navigation Links */}
        <nav className="hidden md:flex items-center gap-8 font-medium text-sm text-[#786C60]">
          {(['home', 'menu', 'orders', 'loyalty', 'profile'] as ActiveTab[]).map((tab) => {
            const labelMap: Record<ActiveTab, string> = {
              home: 'Home',
              menu: 'Menu',
              orders: 'Orders',
              loyalty: 'Loyalty',
              profile: 'Profile',
            };
            const isActive = activeTab === tab;
            return (
              <button
                key={tab}
                onClick={() => setActiveTab(tab)}
                className={`py-1 relative transition-colors ${
                  isActive
                    ? 'text-[#C2671A] font-semibold'
                    : 'hover:text-[#241C15]'
                }`}
              >
                {labelMap[tab]}
                {isActive && (
                  <span className="absolute bottom-0 left-0 w-full h-0.5 bg-[#C2671A] rounded-full animate-fade-in" />
                )}
              </button>
            );
          })}
        </nav>

        {/* Right Actions: Shopping Bag & User Profile */}
        <div className="flex items-center gap-3 sm:gap-4">
          {/* Cart Icon with Counter */}
          <button
            onClick={onOpenCart}
            className="relative p-2.5 rounded-full hover:bg-[#F2E8DC] text-[#241C15] transition-colors focus:outline-none focus:ring-2 focus:ring-[#C2671A]/30"
            aria-label="Shopping Cart"
          >
            <ShoppingBag className="w-6 h-6 stroke-[1.8]" />
            {cartCount > 0 && (
              <span className="absolute top-1 right-1 bg-[#C2671A] text-white text-[10px] font-bold w-4 h-4 rounded-full flex items-center justify-center shadow-sm">
                {cartCount}
              </span>
            )}
          </button>

          {/* Profile Avatar Button */}
          <button 
            onClick={() => setActiveTab('profile')}
            className="w-9 h-9 rounded-full bg-[#241C15] text-[#FAF5EE] flex items-center justify-center hover:opacity-90 transition-opacity focus:outline-none focus:ring-2 focus:ring-[#241C15]/40"
            aria-label="User Profile"
          >
            <User className="w-5 h-5" />
          </button>
        </div>
      </div>
    </header>
  );
};
