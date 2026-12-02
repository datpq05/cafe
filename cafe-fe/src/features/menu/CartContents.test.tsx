import { afterEach, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { useCart } from '../../stores/cart';
import { CartContents } from './CartContents';

const product = { id: 1, name: 'Cà phê sữa', categoryId: 1, categoryName: 'Cà phê', sku: 'CF1', description: null,
  imageUrl: null, badge: null, status: 'ACTIVE', variants: [{ id: 3, name: 'Nhỏ', price: 35000 }] };
function show() {
  render(<Providers><MemoryRouter><CartContents /></MemoryRouter></Providers>);
}
afterEach(() => useCart.getState().clear());

it('món bị xóa: báo không còn bán và khóa tiếp tục', async () => {
  server.use(http.get('*/api/menu/products/1', () => HttpResponse.json({ message: 'x' }, { status: 404 })));
  useCart.getState().add({ productId: 1, variantId: 3, optionIds: [], quantity: 1, notes: '' });
  show();
  expect(await screen.findByText('Món hoặc cỡ đã chọn không còn bán.')).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Tiếp tục đặt món' }).hasAttribute('disabled')).toBe(true);
});

it('có tùy chọn: không khóa tiếp tục, báo tạm tính chưa gồm tùy chọn', async () => {
  server.use(http.get('*/api/menu/products/1', () => HttpResponse.json(product)));
  useCart.getState().add({ productId: 1, variantId: 3, optionIds: [5], quantity: 1, notes: '' });
  show();
  expect(await screen.findByText(/Tạm tính chưa gồm tùy chọn/)).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Tiếp tục đặt món' }).hasAttribute('disabled')).toBe(false);
});
