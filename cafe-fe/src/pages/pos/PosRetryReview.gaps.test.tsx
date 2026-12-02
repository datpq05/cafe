import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { useSession } from '../../stores/session';
import { server } from '../../test/msw';
import { PosOrdersPage } from './PosOrdersPage';

afterEach(() => { useSession.getState().logout(); sessionStorage.removeItem('artisan.pendingWrites'); });

it('giữ khóa gọi món sau lỗi mạng và đóng mở lại hộp thoại', async () => {
  const keys: string[] = [];
  const order = { id: 5, code: 'A5', channel: 'DINE_IN', status: 'PREPARING', paymentStatus: 'UNPAID', items: [], payments: [], total: 0, createdAt: '2026-12-02T01:00:00Z' };
  server.use(
    http.get('*/api/pos/orders', () => HttpResponse.json({ items: [], total: 0 })),
    http.get('*/api/pos/orders/5', () => HttpResponse.json(order)),
    http.get('*/api/menu/categories', () => HttpResponse.json([])),
    http.get('*/api/menu/products', () => HttpResponse.json({ items: [{ id: 1, name: 'Latte', status: 'ACTIVE', variants: [{ id: 1, name: 'M', price: 25000 }] }] })),
    http.post('*/api/pos/orders/5/items', ({ request }) => {
      keys.push(request.headers.get('Idempotency-Key') ?? '');
      return keys.length === 1 ? HttpResponse.error() : HttpResponse.json(order);
    }),
  );
  useSession.getState().start({ accessToken: 'test', expiresAt: '2099-01-01T00:00:00Z', employee: { id: 1, code: 'TN', fullName: 'Thu ngân', position: 'TN', permissions: ['ORDER_CREATE'] } });
  render(<Providers><MemoryRouter initialEntries={['/pos/orders/5']}><Routes><Route path="/pos/orders/:id" element={<PosOrdersPage />} /></Routes></MemoryRouter></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Gọi thêm món' }));
  await user.click(await screen.findByRole('button', { name: /Latte.*25\.000/ }));
  await user.click(screen.getByRole('button', { name: 'Thêm vào đơn' }));
  await screen.findByRole('alert');
  await user.click(screen.getByRole('button', { name: 'Đóng' }));
  await user.click(screen.getByRole('button', { name: 'Gọi thêm món' }));
  expect(screen.getByText(/đang chờ đối soát/)).toBeTruthy();
  await user.click(await screen.findByRole('button', { name: /Latte.*25\.000/ }));
  await user.click(screen.getByRole('button', { name: 'Thêm vào đơn' }));
  await waitFor(() => expect(keys).toHaveLength(2));
  expect(keys[0]).toBeTruthy();
  expect(keys[1]).toBe(keys[0]);
});
