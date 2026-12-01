import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ProductDetailModal } from './ProductDetailModal';
import type { Product } from '../types';

const productA: Product = {
  id: 'prod-a',
  name: 'Cà phê sữa đá',
  description: 'Món A',
  price: 35,
  category: 'coffee',
  rating: 4.8,
  reviewCount: 20,
  image: 'https://example.com/a.jpg',
  inStock: true,
  options: {
    sizes: [
      { name: 'S', price: 0 },
      { name: 'M', price: 5 },
    ],
    sugarLevels: ['0%', '50%', '100%'],
    iceLevels: ['Less', 'Normal', 'Extra'],
    toppings: [{ name: 'Trân châu', price: 8 }],
  },
};

const productB: Product = {
  id: 'prod-b',
  name: 'Trà đào cam sả',
  description: 'Món B',
  price: 45,
  category: 'tea',
  rating: 4.9,
  reviewCount: 15,
  image: 'https://example.com/b.jpg',
  inStock: true,
  options: {
    sizes: [
      { name: 'Nhỏ', price: 0 },
      { name: 'Lớn', price: 10 },
    ],
    sugarLevels: ['30%', '70%', '50%'],
    iceLevels: ['Ít đá', 'Không đá', 'Normal'],
    toppings: [{ name: 'Thạch đào', price: 7 }],
  },
};

describe('ProductDetailModal', () => {
  it('resets selected options, notes, and quantity when switching from product A to product B while open', async () => {
    const user = userEvent.setup();
    const onClose = vi.fn();
    const onAddToCart = vi.fn();

    const { rerender } = render(
      <ProductDetailModal product={productA} onClose={onClose} onAddToCart={onAddToCart} />
    );

    await user.click(screen.getByRole('button', { name: /^M\b/ }));
    await user.click(screen.getByRole('button', { name: '100%' }));
    await user.click(screen.getByRole('button', { name: 'Less' }));
    await user.click(screen.getByText('Trân châu'));
    await user.type(
      screen.getByPlaceholderText('e.g. Less sweet, extra hot, oat milk...'),
      'Ít ngọt thôi'
    );

    const qtyValue = screen.getByText('1');
    const qtyButtons = qtyValue.parentElement?.querySelectorAll('button');
    expect(qtyButtons).toHaveLength(2);
    await user.click(qtyButtons![1]);
    expect(screen.getByText('2')).toBeTruthy();

    rerender(
      <ProductDetailModal product={productB} onClose={onClose} onAddToCart={onAddToCart} />
    );

    expect(screen.getByText('Trà đào cam sả')).toBeTruthy();
    expect(
      (screen.getByPlaceholderText('e.g. Less sweet, extra hot, oat milk...') as HTMLInputElement)
        .value
    ).toBe('');
    expect(screen.getByText('1')).toBeTruthy();

    await user.click(screen.getByRole('button', { name: /Add to Order/i }));

    expect(onAddToCart).toHaveBeenCalledTimes(1);
    expect(onAddToCart).toHaveBeenCalledWith(
      productB,
      1,
      { name: 'Nhỏ', price: 0 },
      '50%',
      'Normal',
      [],
      ''
    );
  });
});
