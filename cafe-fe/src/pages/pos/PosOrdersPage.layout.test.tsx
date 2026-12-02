import { afterEach, expect, it } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';
import { PosOrdersPage } from './PosOrdersPage';

// Luồng Sơ đồ bàn → "Mở đơn": chi tiết đơn phải thấy ngay trong khung riêng, không nằm dưới cả danh sách.
const order = {
  id: 5, code: 'A005', channel: 'DINE_IN', tableCode: 'B05', status: 'PREPARING', paymentStatus: 'UNPAID',
  total: 50000, createdAt: '2026-12-02T01:00:00Z', payments: [], warnings: [],
  items: [{ id: 11, variantId: 1, productName: 'Latte', variantName: 'M', quantity: 1, note: '', lineTotal: 50000, kitchenStatus: 'QUEUED' }],
};

function renderAt(entry: string | { pathname: string; state: unknown }) {
  useSession.getState().start({
    accessToken: '', expiresAt: '2099-01-01T00:00:00Z',
    employee: { id: 1, code: 'TN', fullName: 'Thu ngân', position: 'Thu ngân', permissions: ['ORDER_CREATE', 'ORDER_PAYMENT'] },
  });
  server.use(
    http.get('*/api/pos/orders', () => HttpResponse.json({ items: [order, { ...order, id: 6, code: 'A006', tableCode: 'B06' }], total: 2 })),
    http.get('*/api/pos/orders/5', () => HttpResponse.json(order)),
    http.get('*/api/menu/products', () => HttpResponse.json({ items: [] })),
  );
  return render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter initialEntries={[entry]}><Routes>
      <Route path="/pos/orders" element={<PosOrdersPage />} />
      <Route path="/pos/orders/:id" element={<PosOrdersPage />} />
    </Routes></MemoryRouter>
  </QueryClientProvider>);
}

afterEach(() => useSession.getState().logout());

it('mở đơn từ sơ đồ bàn: chi tiết ở khung riêng, đơn được đánh dấu và có đường về sơ đồ bàn', async () => {
  renderAt({ pathname: '/pos/orders/5', state: { from: 'tables' } });
  const detail = screen.getByRole('complementary', { name: 'Chi tiết đơn' });
  expect(await within(detail).findByRole('heading', { name: 'Chi tiết A005' })).toBeTruthy();
  expect(within(detail).getByRole('link', { name: '← Sơ đồ bàn' }).getAttribute('href')).toBe('/pos/tables');
  expect(document.activeElement).toBe(detail);
  const selected = (await screen.findByRole('link', { name: 'A005' })).closest('article');
  expect(selected?.getAttribute('aria-current')).toBe('true');
  expect(screen.getByRole('link', { name: 'A006' }).closest('article')?.getAttribute('aria-current')).toBeNull();
});

it('chưa chọn đơn: khung chi tiết hướng dẫn chọn đơn, không có nút về sơ đồ bàn', async () => {
  renderAt('/pos/orders');
  const detail = screen.getByRole('complementary', { name: 'Chi tiết đơn' });
  expect(within(detail).getByText(/Chọn mã đơn ở danh sách/)).toBeTruthy();
  expect(within(detail).queryByRole('link', { name: '← Sơ đồ bàn' })).toBeNull();
  expect(await screen.findByRole('link', { name: 'A005' })).toBeTruthy();
});
