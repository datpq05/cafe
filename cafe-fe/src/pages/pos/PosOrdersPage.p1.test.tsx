import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';
import { PosOrdersPage } from './PosOrdersPage';

const base = { id: 5, code: 'A005', channel: 'DINE_IN', tableCode: 'B01', status: 'PREPARING', paymentStatus: 'UNPAID', total: 0, createdAt: '2026-12-02T01:00:00Z', items: [], payments: [] };
const products = [
  { id: 1, name: 'Latte', sku: 'LATTE', status: 'ACTIVE', availableForSale: true, variants: [{ id: 11, name: 'M', price: 50000 }], optionGroups: [{ id: 7, name: 'Đường', required: true, minSelect: 1, maxSelect: 1, values: [{ id: 18, name: 'Ít đường', price: 5000, available: true }] }] },
  { id: 2, name: 'Trà ngoài giờ', status: 'ACTIVE', availableForSale: false, variants: [{ id: 12, name: 'M', price: 30000 }] },
];
function Location() { const location = useLocation(); return <span>Đường dẫn {location.pathname} · {String((location.state as { from?: string } | null)?.from)}</span>; }
function setup(paid = false) {
  let body: unknown;
  let key: string | null = null;
  const order = { ...base, paymentStatus: paid ? 'PAID' : 'UNPAID' };
  server.use(
    http.get('*/api/pos/orders', () => HttpResponse.json({ items: [], total: 0 })),
    http.get('*/api/pos/orders/:id', ({ params }) => HttpResponse.json(params.id === '6' ? { ...base, id: 6, code: 'A006' } : order)),
    http.get('*/api/menu/categories', () => HttpResponse.json([])),
    http.get('*/api/menu/products', () => HttpResponse.json({ items: products, page: 0, size: 100, total: 2 })),
    http.post('*/api/pos/orders/5/items', async ({ request }) => {
      body = await request.json();
      key = request.headers.get('Idempotency-Key');
      return HttpResponse.json(paid ? { ...base, id: 6, code: 'A006' } : order, { status: 201 });
    }),
  );
  useSession.getState().start({ accessToken: '', expiresAt: '2099-01-01T00:00:00Z', employee: { id: 1, code: 'TN', fullName: 'Thu ngân', position: 'Thu ngân', permissions: ['ORDER_CREATE'] } });
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter initialEntries={[{ pathname: '/pos/orders/5', state: { from: 'tables' } }]}>
      <Location /><Routes><Route path="/pos/orders/:id" element={<PosOrdersPage />} /></Routes>
    </MemoryRouter>
  </QueryClientProvider>);
  return { result: () => ({ body, key }) };
}
afterEach(() => useSession.getState().logout());

it('bắt chọn nhóm bắt buộc và gửi đúng tùy chọn', async () => {
  const { result } = setup();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Gọi thêm món' }));
  const dialog = screen.getByRole('dialog');
  expect(within(dialog).getByText('Món sẽ được thêm vào đơn A005.')).toBeTruthy();
  await user.click(await within(dialog).findByRole('button', { name: /Latte/ }));
  expect((within(dialog).getByRole('button', { name: 'Thêm vào đơn' }) as HTMLButtonElement).disabled).toBe(true);
  await user.click(within(dialog).getByLabelText(/Ít đường/));
  await user.click(within(dialog).getByRole('button', { name: 'Thêm vào đơn' }));
  await waitFor(() => expect(result().body).toEqual({ items: [{ variantId: 11, quantity: 1, note: '', optionValueIds: [18] }] }));
  expect(result().key).toBeTruthy();
  expect(await screen.findByText('Đã thêm 1 món vào đơn A005')).toBeTruthy();
});

it('đơn đã trả tạo đơn mới, thông báo mã và giữ nguồn điều hướng', async () => {
  setup(true);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Gọi thêm món' }));
  expect(screen.getByText(/Đơn A005 đã thanh toán — món thêm sẽ tạo đơn mới và thu tiền riêng/)).toBeTruthy();
  await user.click(await screen.findByRole('button', { name: /Latte/ }));
  await user.click(screen.getByLabelText(/Ít đường/));
  await user.click(screen.getByRole('button', { name: 'Thêm vào đơn' }));
  expect(await screen.findByText(/Đã tạo đơn gọi thêm A006 · Số gọi/)).toBeTruthy();
  expect(await screen.findByText('Đường dẫn /pos/orders/6 · tables')).toBeTruthy();
});

it('vô hiệu món ngoài giờ', async () => {
  setup();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Gọi thêm món' }));
  expect((await screen.findByRole('button', { name: /Trà ngoài giờ/ }) as HTMLButtonElement).disabled).toBe(true);
  expect(screen.getByText('Ngoài giờ')).toBeTruthy();
});
