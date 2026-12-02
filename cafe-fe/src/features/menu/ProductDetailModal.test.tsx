import { expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ProductDetailModal } from './ProductDetailModal';
import type { MenuProduct } from '../../types/menu';

const product: MenuProduct = { id: 1, name: 'Cà phê sữa', sku: 'CF', description: null, imageUrl: null,
  badge: null, status: 'ACTIVE', categoryId: 1, categoryName: 'Cà phê',
  variants: [{ id: 1, name: 'Nhỏ', price: 35000 }, { id: 2, name: 'Lớn', price: 45000 }] };
it('đổi món khi đang mở sẽ đặt lại cỡ, ghi chú và số lượng', async () => {
  const user = userEvent.setup();
  const onAdd = vi.fn();
  const props = { onClose: vi.fn(), onAdd };
  const { rerender } = render(<ProductDetailModal product={product} {...props} />);
  await user.click(screen.getByRole('button', { name: /Lớn/ }));
  await user.type(screen.getByLabelText('Ghi chú cho quán'), 'Ít ngọt');
  await user.click(screen.getByLabelText('Tăng số lượng'));
  expect(screen.getByRole('button', { name: /Thêm vào giỏ · 90.000/ })).toBeTruthy();
  rerender(<ProductDetailModal product={{ ...product, id: 2, name: 'Trà đào' }} {...props} />);
  await user.click(screen.getByRole('button', { name: /Thêm vào giỏ/ }));
  expect(onAdd).toHaveBeenCalledWith({ productId: 2, variantId: 1, optionIds: [], notes: '', quantity: 1 });
});

it('hiển thị trọn vẹn ảnh món trong modal với object-contain và fallback khi ảnh lỗi', () => {
  const withImage: MenuProduct = { ...product, imageUrl: 'https://example.com/latte.jpg' };
  render(<ProductDetailModal product={withImage} onClose={vi.fn()} onAdd={vi.fn()} />);
  const img = screen.getByRole('img', { name: 'Cà phê sữa' });
  expect(img.className).toContain('object-contain');
  fireEvent.error(img);
  expect(screen.queryByRole('img', { name: 'Cà phê sữa' })).toBeNull();
});
