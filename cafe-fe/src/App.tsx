import React, { useState, useMemo } from 'react';
import { Header } from './components/Header';
import { SearchAndFilter } from './components/SearchAndFilter';
import { CategoryTabs } from './components/CategoryTabs';
import { ProductGrid } from './components/ProductGrid';
import { FloatingCartBar } from './components/FloatingCartBar';
import { BottomNav } from './components/BottomNav';
import { ProductDetailModal } from './components/ProductDetailModal';
import { CartDrawer } from './components/CartDrawer';
import { FilterModal } from './components/FilterModal';
import { MOCK_PRODUCTS } from './data/mockData';
import type { Product, CartItem, ActiveTab, ProductOption } from './types';

export function App() {
  // Navigation State
  const [activeTab, setActiveTab] = useState<ActiveTab>('menu');

  // Search & Filter States
  const [searchQuery, setSearchQuery] = useState<string>('');
  const [selectedCategory, setSelectedCategory] = useState<string>('all');
  const [sortBy, setSortBy] = useState<string>('popular');
  const [maxPrice, setMaxPrice] = useState<number>(10);
  const [minRating, setMinRating] = useState<number>(0);
  const [isFilterOpen, setIsFilterOpen] = useState<boolean>(false);

  // Modals & Drawers State
  const [selectedProduct, setSelectedProduct] = useState<Product | null>(null);
  const [isCartOpen, setIsCartOpen] = useState<boolean>(false);

  // Cart State pre-populated to match screenshot ($9.75 total, 2 items)
  const [cartItems, setCartItems] = useState<CartItem[]>([
    {
      cartItemId: 'artisan-latte-init',
      product: MOCK_PRODUCTS[0], // Artisan Latte ($4.50)
      quantity: 1,
      options: {
        size: MOCK_PRODUCTS[0].options?.sizes?.[0],
      },
      itemTotalPrice: 4.5,
    },
    {
      cartItemId: 'oolong-milk-tea-init',
      product: MOCK_PRODUCTS[1], // Oolong Milk Tea ($5.25)
      quantity: 1,
      options: {
        size: MOCK_PRODUCTS[1].options?.sizes?.[0],
      },
      itemTotalPrice: 5.25,
    },
  ]);

  // Toast notification on item added
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  const showToast = (message: string) => {
    setToastMessage(message);
    setTimeout(() => setToastMessage(null), 2500);
  };

  // Quick Add Item to Cart
  const handleQuickAdd = (product: Product, e: React.MouseEvent) => {
    e.stopPropagation();
    const defaultSize = product.options?.sizes?.[0];
    const unitPrice = product.price + (defaultSize ? defaultSize.price : 0);
    const existingIndex = cartItems.findIndex((item) => item.product.id === product.id);

    if (existingIndex > -1) {
      const updated = [...cartItems];
      updated[existingIndex].quantity += 1;
      updated[existingIndex].itemTotalPrice = updated[existingIndex].quantity * unitPrice;
      setCartItems(updated);
    } else {
      const newItem: CartItem = {
        cartItemId: `${product.id}-${Date.now()}`,
        product,
        quantity: 1,
        options: { size: defaultSize },
        itemTotalPrice: unitPrice,
      };
      setCartItems([...cartItems, newItem]);
    }
    showToast(`Added ${product.name} to cart!`);
  };

  // Full Customization Add to Cart
  const handleAddToCart = (
    product: Product,
    quantity: number,
    selectedSize?: ProductOption,
    selectedSugar?: string,
    selectedIce?: string,
    selectedToppings?: ProductOption[],
    notes?: string
  ) => {
    const basePrice = product.price;
    const sizePrice = selectedSize ? selectedSize.price : 0;
    const toppingsPrice = selectedToppings
      ? selectedToppings.reduce((sum, t) => sum + t.price, 0)
      : 0;
    const unitPrice = basePrice + sizePrice + toppingsPrice;

    const newItem: CartItem = {
      cartItemId: `${product.id}-${Date.now()}`,
      product,
      quantity,
      options: {
        size: selectedSize,
        sugar: selectedSugar,
        ice: selectedIce,
        toppings: selectedToppings,
        notes,
      },
      itemTotalPrice: unitPrice * quantity,
    };

    setCartItems([...cartItems, newItem]);
    showToast(`Added ${quantity}x ${product.name} to cart!`);
  };

  // Cart quantity update
  const handleUpdateCartQuantity = (cartItemId: string, newQuantity: number) => {
    if (newQuantity <= 0) {
      handleRemoveCartItem(cartItemId);
      return;
    }
    setCartItems(
      cartItems.map((item) => {
        if (item.cartItemId === cartItemId) {
          const unitPrice = item.itemTotalPrice / item.quantity;
          return {
            ...item,
            quantity: newQuantity,
            itemTotalPrice: unitPrice * newQuantity,
          };
        }
        return item;
      })
    );
  };

  // Cart remove item
  const handleRemoveCartItem = (cartItemId: string) => {
    setCartItems(cartItems.filter((item) => item.cartItemId !== cartItemId));
  };

  // Filtered & Sorted Products
  const filteredProducts = useMemo(() => {
    return MOCK_PRODUCTS.filter((product) => {
      // Category filter
      if (selectedCategory !== 'all' && product.category !== selectedCategory) {
        return false;
      }
      // Search query
      if (
        searchQuery &&
        !product.name.toLowerCase().includes(searchQuery.toLowerCase()) &&
        !product.description.toLowerCase().includes(searchQuery.toLowerCase())
      ) {
        return false;
      }
      // Price filter
      if (product.price > maxPrice) return false;
      // Rating filter
      if (product.rating < minRating) return false;

      return true;
    }).sort((a, b) => {
      if (sortBy === 'rating') return b.rating - a.rating;
      if (sortBy === 'price-low') return a.price - b.price;
      if (sortBy === 'price-high') return b.price - a.price;
      return b.reviewCount - a.reviewCount; // 'popular'
    });
  }, [selectedCategory, searchQuery, maxPrice, minRating, sortBy]);

  const cartCount = cartItems.reduce((acc, item) => acc + item.quantity, 0);

  // Main UI Content Renderer
  const renderMainContent = () => (
    <div className="flex flex-col min-h-full pb-28 md:pb-12 bg-[#FAF5EE]">
      {/* Header */}
      <Header
        cartCount={cartCount}
        onOpenCart={() => setIsCartOpen(true)}
        activeTab={activeTab}
        setActiveTab={setActiveTab}
      />

      {/* Main Container */}
      <main className="flex-1 max-w-6xl w-full mx-auto px-4 sm:px-8 pt-4 sm:pt-6 space-y-4 sm:space-y-6">
        {/* Search & Filter Component */}
        <SearchAndFilter
          searchQuery={searchQuery}
          setSearchQuery={setSearchQuery}
          onOpenFilter={() => setIsFilterOpen(true)}
          isFilterActive={maxPrice < 10 || minRating > 0 || sortBy !== 'popular'}
        />

        {/* Category Pill Tabs */}
        <CategoryTabs
          selectedCategory={selectedCategory}
          onSelectCategory={setSelectedCategory}
        />

        {/* Tab View Routing */}
        {activeTab === 'menu' || activeTab === 'home' ? (
          <div className="space-y-4">
            <div className="flex items-center justify-between">
              <h1 className="text-xl sm:text-2xl font-bold text-[#241C15] font-serif">
                {selectedCategory === 'all'
                  ? 'All Menu Items'
                  : selectedCategory.toUpperCase()}
              </h1>
              <span className="text-xs text-[#786C60]">
                Showing {filteredProducts.length} items
              </span>
            </div>

            {/* Product Cards Grid */}
            <ProductGrid
              products={filteredProducts}
              onSelectProduct={(product) => setSelectedProduct(product)}
              onQuickAdd={handleQuickAdd}
              cartItems={cartItems}
            />
          </div>
        ) : activeTab === 'orders' ? (
          <div className="bg-white rounded-3xl p-8 card-shadow text-center text-[#786C60] space-y-3">
            <h2 className="text-2xl font-bold text-[#241C15] font-serif">Order History</h2>
            <p className="text-sm">You have 1 active order in progress (#ART-8942).</p>
            <div className="inline-block bg-[#F2E8DC] text-[#241C15] font-semibold text-xs px-4 py-2 rounded-full">
              Status: Preparing (Estimated 8 mins)
            </div>
          </div>
        ) : activeTab === 'loyalty' ? (
          <div className="bg-gradient-to-br from-[#241C15] to-[#3D2E24] rounded-3xl p-8 text-white shadow-xl space-y-4">
            <div className="flex justify-between items-start">
              <div>
                <span className="text-xs uppercase tracking-widest text-[#E07A2B] font-bold">
                  Artisan Loyalty Member
                </span>
                <h2 className="text-3xl font-bold font-serif mt-1">240 Points</h2>
              </div>
              <div className="bg-[#E07A2B] text-white text-xs font-bold px-3 py-1 rounded-full">
                Gold Tier
              </div>
            </div>
            <p className="text-xs text-white/80">
              60 points away from your next free Artisan Latte or Oolong Milk Tea!
            </p>
          </div>
        ) : (
          <div className="bg-white rounded-3xl p-8 card-shadow space-y-4 text-[#241C15]">
            <h2 className="text-2xl font-bold font-serif">User Profile</h2>
            <div className="space-y-2 text-sm text-[#786C60]">
              <p><strong className="text-[#241C15]">Name:</strong> Alex Morgan</p>
              <p><strong className="text-[#241C15]">Email:</strong> alex.morgan@example.com</p>
              <p><strong className="text-[#241C15]">Favorite Drink:</strong> Artisan Latte</p>
            </div>
          </div>
        )}
      </main>

      {/* Floating Cart Pill Bar */}
      <FloatingCartBar
        cartItems={cartItems}
        onOpenCart={() => setIsCartOpen(true)}
      />

      {/* Mobile Bottom Navigation Bar */}
      <BottomNav activeTab={activeTab} setActiveTab={setActiveTab} />
    </div>
  );

  return (
    <div className="min-h-screen bg-[#FAF5EE] flex flex-col font-sans">
      {/* Toast Notification */}
      {toastMessage && (
        <div className="fixed top-14 left-1/2 -translate-x-1/2 z-50 bg-[#241C15] text-[#FAF5EE] text-xs font-semibold px-4 py-2.5 rounded-full shadow-2xl border border-white/10 animate-fade-in flex items-center gap-2">
          <span className="w-2 h-2 rounded-full bg-[#E07A2B]" />
          <span>{toastMessage}</span>
        </div>
      )}

      {/* Main Responsive Cafe Interface */}
      <div className="flex-1 bg-[#FAF5EE]">
        {renderMainContent()}
      </div>


      {/* Product Detail Modal */}
      <ProductDetailModal
        product={selectedProduct}
        onClose={() => setSelectedProduct(null)}
        onAddToCart={handleAddToCart}
      />

      {/* Cart Slide-Over Drawer */}
      <CartDrawer
        isOpen={isCartOpen}
        onClose={() => setIsCartOpen(false)}
        cartItems={cartItems}
        onUpdateQuantity={handleUpdateCartQuantity}
        onRemoveItem={handleRemoveCartItem}
        onClearCart={() => setCartItems([])}
      />

      {/* Filter Modal */}
      <FilterModal
        isOpen={isFilterOpen}
        onClose={() => setIsFilterOpen(false)}
        sortBy={sortBy}
        setSortBy={setSortBy}
        maxPrice={maxPrice}
        setMaxPrice={setMaxPrice}
        minRating={minRating}
        setMinRating={setMinRating}
        onReset={() => {
          setSortBy('popular');
          setMaxPrice(10);
          setMinRating(0);
          setIsFilterOpen(false);
        }}
      />
    </div>
  );
}

export default App;
