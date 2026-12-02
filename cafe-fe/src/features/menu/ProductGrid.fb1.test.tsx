import { expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { ProductGrid } from './ProductGrid';
import { ProductDetailModal } from './ProductDetailModal';
import type { MenuProduct } from '../../types/menu';

it('chặn thêm món ngoài giờ trên lưới và chi tiết', () => {
  const product: MenuProduct = { id: 1, sku: 'CF', name: 'Latte', description: null, imageUrl: null, badge: null, status: 'ACTIVE', availableForSale: false, categoryId: 1, categoryName: 'Cà phê', variants: [{ id: 1, name: 'M', price: 50000 }] };
  render(<><ProductGrid products={[product]} onSelect={vi.fn()} onQuickAdd={vi.fn()} /><ProductDetailModal product={product} onClose={vi.fn()} onAdd={vi.fn()} /></>);
  expect(screen.getAllByText('Ngoài giờ bán')).toHaveLength(2);
  expect((screen.getByRole('button', { name: 'Thêm Latte vào giỏ' }) as HTMLButtonElement).disabled).toBe(true);
  expect((screen.getByRole('button', { name: 'Ngoài giờ bán' }) as HTMLButtonElement).disabled).toBe(true);
});
