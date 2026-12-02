import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';
import { PosOrdersPage } from './PosOrdersPage';
import { KitchenPage } from './KitchenPage';

function renderPage(kitchen = false) {
  useSession.getState().start({
    accessToken: '', expiresAt: '2099-01-01T00:00:00Z',
    employee: { id: 1, code: 'TN', fullName: 'Thu ngân', position: 'Thu ngân', permissions: ['ORDER_CREATE', 'KITCHEN_UPDATE', 'ORDER_PAYMENT'] },
  });
  return render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter initialEntries={[kitchen ? '/pos/kitchen' : '/pos/orders/5']}><Routes>
      <Route path="/pos/orders/:id" element={<PosOrdersPage />} />
      <Route path="/pos/kitchen" element={<KitchenPage />} />
    </Routes></MemoryRouter>
  </QueryClientProvider>);
}

afterEach(() => useSession.getState().logout());

function mockOrder() {
  const calls: { method: string; body: unknown }[] = [];
  let order = {
    id: 5, code: 'A005', channel: 'DINE_IN', status: 'PREPARING', paymentStatus: 'UNPAID',
    total: 50000, createdAt: '2026-12-02T01:00:00Z',
    items: [
      { id: 11, variantId: 1, productName: 'Latte', variantName: 'M', quantity: 1, note: '', lineTotal: 25000, kitchenStatus: 'QUEUED' },
      { id: 12, variantId: 2, productName: 'Trà', variantName: 'M', quantity: 1, note: '', lineTotal: 25000, kitchenStatus: 'PREPARING' },
    ], payments: [], warnings: [],
  };
  server.use(
    http.get('*/api/pos/orders', () => HttpResponse.json({ items: [], total: 0 })),
    http.get('*/api/pos/orders/5', () => HttpResponse.json(order)),
    http.get('*/api/menu/categories', () => HttpResponse.json([])),
    http.get('*/api/menu/products', () => HttpResponse.json({ items: [{ id: 1, name: 'Latte', status: 'ACTIVE', variants: [{ id: 1, name: 'M', price: 25000 }] }] })),
    http.patch('*/api/pos/orders/5/items/11', async ({ request }) => {
      const body = await request.json() as { quantity: number; note: string };
      calls.push({ method: 'patch', body });
      order = { ...order, items: order.items.map(i => i.id === 11 ? { ...i, ...body } : i) };
      return HttpResponse.json(order);
    }),
    http.post('*/api/pos/orders/5/items', async ({ request }) => {
      calls.push({ method: 'add', body: await request.json() });
      return HttpResponse.json(order, { status: 201 });
    }),
    http.delete('*/api/pos/orders/5/items/11', () => {
      calls.push({ method: 'delete', body: null });
      order = { ...order, items: order.items.filter(i => i.id !== 11) };
      return HttpResponse.json(order);
    }),
    http.post('*/api/pos/approvals', async ({ request }) => {
      calls.push({ method: 'pin', body: await request.json() });
      return HttpResponse.json({ approvalToken: 'approval-test' });
    }),
    http.post('*/api/pos/orders/5/items/12/cancel', async ({ request }) => {
      calls.push({ method: 'cancel', body: await request.json() });
      order = { ...order, items: order.items.map(i => i.id === 12 ? { ...i, kitchenStatus: 'CANCELLED' } : i) };
      return HttpResponse.json(order);
    }),
  );
  return calls;
}

it('sửa số lượng/ghi chú, gọi thêm món và xác nhận trước khi xóa món chờ pha', async () => {
  const calls = mockOrder();
  renderPage();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Sửa Latte' }));
  await user.clear(screen.getByLabelText('Số lượng món'));
  await user.type(screen.getByLabelText('Số lượng món'), '2');
  await user.type(screen.getByLabelText('Ghi chú món'), 'Ít đá');
  await user.click(screen.getByRole('button', { name: 'Lưu món' }));
  await waitFor(() => expect(calls).toContainEqual({ method: 'patch', body: { quantity: 2, note: 'Ít đá' } }));
  await user.click(screen.getByRole('button', { name: 'Gọi thêm món' }));
  await user.click(await screen.findByRole('button', { name: /Latte.*25\.000/ }));
  await user.click(screen.getByRole('button', { name: 'Thêm vào đơn' }));
  await waitFor(() => expect(calls).toContainEqual({ method: 'add', body: { items: [{ variantId: 1, quantity: 1, note: '', optionValueIds: [] }] } }));
  await user.click(screen.getByRole('button', { name: 'Xóa Latte' }));
  expect(calls.some(c => c.method === 'delete')).toBe(false);
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận' }));
  await waitFor(() => expect(calls.some(c => c.method === 'delete')).toBe(true));
});

it('hủy món đã pha qua xác nhận và PIN có target order-item chính xác', async () => {
  const calls = mockOrder();
  renderPage();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Hủy Trà' }));
  await user.type(screen.getByLabelText('Lý do hủy món'), 'Khách đổi món');
  await user.click(screen.getByRole('button', { name: 'Tiếp tục hủy món' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận' }));
  expect(calls.some(c => c.method === 'cancel')).toBe(false);
  await user.type(screen.getByLabelText('Mã nhân viên'), 'QL01');
  await user.type(screen.getByLabelText('Mã PIN'), '1234');
  await user.click(screen.getByRole('button', { name: 'Xác nhận' }));
  await waitFor(() => expect(calls).toContainEqual({
    method: 'pin', body: { employeeCode: 'QL01', pin: '1234', permission: 'ORDER_CANCEL', target: 'order-item:12' },
  }));
  await waitFor(() => expect(calls).toContainEqual({
    method: 'cancel', body: { reason: 'Khách đổi món', approvalToken: 'approval-test' },
  }));
  expect(await screen.findByText('Đã hủy')).toBeTruthy();
});

it('KDS bắt đầu riêng món gọi thêm và hiện lỗi server khi không chuyển được', async () => {
  let started = false;
  server.use(
    http.get('*/api/pos/kitchen', () => HttpResponse.json([{
      orderId: 5, code: 'A005', channel: 'DINE_IN', createdAt: '2026-12-02T01:00:00Z', overdue: false,
      items: [{ id: 11, productName: 'Latte', variantName: 'M', quantity: 1, kitchenStatus: 'QUEUED' }],
    }])),
    http.post('*/api/pos/orders/5/items/11/start', () => {
      started = true;
      return HttpResponse.json({ code: 'ORDER_INVALID_TRANSITION', message: 'Món đã bắt đầu ở máy khác' }, { status: 409 });
    }),
  );
  renderPage(true);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Pha Latte' }));
  expect((await screen.findByRole('alert')).textContent).toContain('Món đã bắt đầu ở máy khác');
  expect(started).toBe(true);
});

it('giữ form sửa món khi server từ chối đơn đã khóa', async () => {
  mockOrder();
  server.use(http.patch('*/api/pos/orders/5/items/11', () =>
    HttpResponse.json({ code: 'ORDER_LOCKED', message: 'Đơn đã thanh toán ở máy khác' }, { status: 409 })));
  renderPage();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Sửa Latte' }));
  await user.type(screen.getByLabelText('Ghi chú món'), 'Ít đá');
  await user.click(screen.getByRole('button', { name: 'Lưu món' }));
  expect((await screen.findByRole('alert')).textContent).toContain('Đơn đã thanh toán ở máy khác');
  expect((screen.getByLabelText('Ghi chú món') as HTMLInputElement).value).toBe('Ít đá');
});

it('PIN sai không gọi endpoint hủy món', async () => {
  const calls = mockOrder();
  server.use(http.post('*/api/pos/approvals', () =>
    HttpResponse.json({ code: 'PIN_INVALID', message: 'PIN quản lý không đúng' }, { status: 403 })));
  renderPage();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Hủy Trà' }));
  await user.type(screen.getByLabelText('Lý do hủy món'), 'Khách đổi món');
  await user.click(screen.getByRole('button', { name: 'Tiếp tục hủy món' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận' }));
  await user.type(screen.getByLabelText('Mã nhân viên'), 'QL01');
  await user.type(screen.getByLabelText('Mã PIN'), '1111');
  await user.click(screen.getByRole('button', { name: 'Xác nhận' }));
  expect(await screen.findByText('PIN quản lý không đúng')).toBeTruthy();
  expect(calls.some(c => c.method === 'cancel')).toBe(false);
});

it('KDS bắt đầu món thành công và tải lại trạng thái từ server', async () => {
  let started = false;
  server.use(
    http.get('*/api/pos/kitchen', () => HttpResponse.json([{
      orderId: 5, code: 'A005', channel: 'DINE_IN', createdAt: '2026-12-02T01:00:00Z', overdue: false,
      items: [{ id: 11, productName: 'Latte', variantName: 'M', quantity: 1, kitchenStatus: started ? 'PREPARING' : 'QUEUED' }],
    }])),
    http.post('*/api/pos/orders/5/items/11/start', () => {
      started = true;
      return HttpResponse.json({ id: 5 });
    }),
  );
  renderPage(true);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Pha Latte' }));
  expect(await screen.findByText('Đang pha')).toBeTruthy();
  expect(screen.queryByRole('button', { name: 'Pha Latte' })).toBeNull();
});
