import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';
import { PosOrdersPage } from './PosOrdersPage';

// Chi tiết đơn phải thấy ngay trong khung riêng, không nằm dưới cả danh sách.
const order = {
  id: 5, code: 'A005', channel: 'DINE_IN', tableCode: 'B05', status: 'PREPARING', paymentStatus: 'UNPAID',
  total: 50000, createdAt: '2026-12-02T01:00:00Z', payments: [], warnings: [],
  items: [{ id: 11, variantId: 1, productName: 'Latte', variantName: 'M', quantity: 1, note: '', lineTotal: 50000, kitchenStatus: 'QUEUED' }],
};

function renderAt(entry: string | { pathname: string; state: unknown }) {
  useSession.getState().start({
    accessToken: '', expiresAt: '2099-01-01T00:00:00Z',
    employee: { id: 1, code: 'TN', fullName: 'Thu ngân', position: 'Thu ngân', permissions: ['ORDER_CREATE', 'ORDER_PAYMENT', 'ORDER_CANCEL'] },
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

it('ẩn hủy đơn đã thanh toán nhưng vẫn cho phép hủy đơn chưa thanh toán', async () => {
  renderAt('/pos/orders');
  server.use(http.get('*/api/pos/orders', () => HttpResponse.json({
    items: [order, { ...order, id: 6, code: 'A006', paymentStatus: 'PAID' }], total: 2,
  })));
  const unpaid = (await screen.findByRole('link', { name: 'A005' })).closest('article')!;
  const paid = (await screen.findByRole('link', { name: 'A006' })).closest('article')!;
  expect(within(unpaid).getByRole('button', { name: 'Hủy đơn' })).toBeTruthy();
  expect(within(paid).queryByRole('button', { name: 'Hủy đơn' })).toBeNull();
});

it('lọc mặc định hôm nay theo giờ Việt Nam và gửi khoảng ngày đã chọn', async () => {
  const requested: string[] = [];
  renderAt('/pos/orders');
  server.use(http.get('*/api/pos/orders', ({ request }) => {
    requested.push(new URL(request.url).search);
    return HttpResponse.json({ items: [], total: 0 });
  }));
  const from = screen.getByLabelText('Từ ngày') as HTMLInputElement;
  const to = screen.getByLabelText('Đến ngày') as HTMLInputElement;
  const today = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date());
  expect(from.value).toBe(today);
  expect(to.value).toBe(today);
  await userEvent.clear(from);
  await userEvent.type(from, '2026-01-01');
  await waitFor(() => expect(requested.some(query => query.includes('from=2026-01-01'))).toBe(true));
});

it('mở đơn: chi tiết ở khung riêng và đơn được đánh dấu', async () => {
  renderAt({ pathname: '/pos/orders/5', state: { from: 'tables' } });
  const detail = screen.getByRole('complementary', { name: 'Chi tiết đơn' });
  expect(await within(detail).findByRole('heading', { name: 'Chi tiết A005' })).toBeTruthy();
  expect(within(detail).queryByRole('link', { name: '← Sơ đồ bàn' })).toBeNull();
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
