import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { PosMainPage } from './PosMainPage';
import { KitchenPage } from './KitchenPage';
import { PosOrdersPage } from './PosOrdersPage';
import { server } from '../../test/msw';
import { usePosCart } from '../../stores/posCart';
import { useSession } from '../../stores/session';

afterEach(() => {
  usePosCart.getState().clear();
  useSession.getState().logout();
});

it('chọn tùy chọn hợp lệ, báo giá từ máy chủ và gửi tùy chọn khi tạo đơn', async () => {
  let quoted: unknown;
  let created: unknown;
  server.use(
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json(null)),
    http.get('*/api/pos/tables', () => HttpResponse.json([])),
    http.get('*/api/menu/categories', () => HttpResponse.json([])),
    http.get('*/api/menu/products', () => HttpResponse.json({ items: [{
      id: 1, name: 'Latte', status: 'ACTIVE', variants: [{ id: 11, name: 'M', price: 50000 }],
      optionGroups: [{ id: 2, name: 'Topping', required: true, minSelect: 1, maxSelect: 1, values: [
        { id: 18, name: 'Trân châu', price: 7000, available: true, default: false },
        { id: 19, name: 'Thạch', price: 5000, available: false, default: false },
      ] }],
    }] })),
    http.post('*/api/public/quote', async ({ request }) => {
      quoted = await request.json();
      return HttpResponse.json({ items: [{ variantId: 11, quantity: 1, unitPrice: 57000, lineTotal: 57000 }], subtotal: 57000, total: 57000, warnings: [] });
    }),
    http.post('*/api/pos/orders', async ({ request }) => {
      created = await request.json();
      return HttpResponse.json({ id: 1, warnings: [] }, { status: 201 });
    }),
  );
  render(<Providers><MemoryRouter><PosMainPage /></MemoryRouter></Providers>);
  const user = userEvent.setup();
  await user.click(screen.getByRole('button', { name: 'Mang đi' }));
  await user.click(await screen.findByRole('button', { name: /Latte/ }));
  await user.click(screen.getByRole('button', { name: 'Thêm vào đơn' }));
  expect(screen.getByRole('alert').textContent).toContain('Topping');
  expect((screen.getByLabelText(/Thạch/) as HTMLInputElement).disabled).toBe(true);
  await user.click(screen.getByLabelText(/Trân châu/));
  await user.click(screen.getByRole('button', { name: 'Thêm vào đơn' }));
  expect(screen.getByText('Topping: Trân châu')).toBeTruthy();
  await waitFor(() => expect(quoted).toMatchObject({ pos: true, channel: 'TAKEAWAY', items: [{ variantId: 11, optionValueIds: [18] }] }));
  expect(within(screen.getByLabelText('Đơn đang tạo')).getAllByText(/57\.000/).length).toBeGreaterThan(0);
  await user.click(screen.getByRole('button', { name: 'Thu tiền' }));
  await waitFor(() => expect(created).toMatchObject({ items: [{ variantId: 11, optionValueIds: [18] }] }));
});

it('KDS hiển thị tùy chọn, giờ lấy và tên trên ly', async () => {
  server.use(http.get('*/api/pos/kitchen', () => HttpResponse.json([{
    orderId: 1, code: 'A1', channel: 'TAKEAWAY', queueNumber: 1, overdue: false,
    createdAt: '2026-12-03T01:00:00Z', pickupAt: '2026-12-03T05:00:00Z', cupName: 'Thảo My',
    items: [{ id: 1, quantity: 1, productName: 'Latte', variantName: 'M', kitchenStatus: 'QUEUED', options: 'Trân châu', note: null }],
  }])));
  render(<Providers><MemoryRouter><KitchenPage /></MemoryRouter></Providers>);
  expect(await screen.findByText(/Trân châu/)).toBeTruthy();
  expect(screen.getByText(/Tên trên ly: Thảo My/)).toBeTruthy();
  expect(screen.getByText(/Giờ lấy:/)).toBeTruthy();
});

it('danh sách đơn hiển thị giờ lấy và tên trên ly', async () => {
  server.use(http.get('*/api/pos/orders', () => HttpResponse.json({ items: [{
    id: 1, code: 'A1', channel: 'TAKEAWAY', queueNumber: 1, status: 'PENDING', paymentStatus: 'UNPAID',
    total: 57000, createdAt: '2026-12-03T01:00:00Z', pickupAt: '2026-12-03T05:00:00Z', cupName: 'Thảo My',
  }] })));
  render(<Providers><MemoryRouter><PosOrdersPage /></MemoryRouter></Providers>);
  expect(await screen.findByText(/Tên trên ly: Thảo My/)).toBeTruthy();
  expect(screen.getByText(/Giờ lấy:/)).toBeTruthy();
});
