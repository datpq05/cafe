import { afterEach, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { AppRoutes } from '../../app/router';
import { server } from '../../test/msw';
import { usePosCart } from '../../stores/posCart';
import { useSession } from '../../stores/session';
import { PosMainPage } from './PosMainPage';

const staffSession = {
  accessToken: 'staff-tok',
  expiresAt: '2099-01-01T00:00:00Z',
  employee: {
    id: 2,
    code: 'TN1',
    fullName: 'Thu ngân',
    position: 'Thu ngân',
    permissions: ['ORDER_CREATE', 'ORDER_PAYMENT', 'CASH_SHIFT', 'ORDER_DISCOUNT', 'ORDER_REFUND'],
  },
};

function renderPos(path: string) {
  useSession.getState().start(staffSession);
  return render(
    <Providers>
      <MemoryRouter initialEntries={[path]}>
        <AppRoutes />
      </MemoryRouter>
    </Providers>,
  );
}

afterEach(() => {
  usePosCart.getState().clear();
  useSession.getState().logout();
});

it('tạo đơn tại quán không cần chọn bàn', async () => {
  let payload: Record<string, unknown> | undefined;
  server.use(
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json(null)),
    http.get('*/api/menu/categories', () => HttpResponse.json([])),
    http.get('*/api/menu/products', () => HttpResponse.json({
      items: [{ id: 1, sku: 'CF1', name: 'Espresso', status: 'ACTIVE', categoryId: 1,
        categoryName: 'Cà phê', variants: [{ id: 11, name: 'M', price: 45000 }] }],
      page: 0, size: 50, total: 1,
    })),
    http.post('*/api/pos/orders', async ({ request }) => {
      payload = await request.json() as Record<string, unknown>;
      return HttpResponse.json({ id: 101, code: 'A101', warnings: [] }, { status: 201 });
    }),
    http.get('*/api/pos/orders/101/invoice', () => HttpResponse.json({ orderId: 101, items: [], payments: [] })),
    http.get('*/api/pos/orders/101', () => HttpResponse.json({ id: 101, code: 'A101', items: [], payments: [] })),
  );
  useSession.getState().start(staffSession);
  render(<Providers><MemoryRouter initialEntries={['/pos']}><Routes>
    <Route path="/pos" element={<PosMainPage />} />
    <Route path="/pos/pay/:id" element={<h1>Thu tiền đơn A101</h1>} />
  </Routes></MemoryRouter></Providers>);
  expect(screen.getByRole('region', { name: 'Danh sách món trong đơn' }).className).toContain('overflow-y-auto');
  const user = userEvent.setup();
  await user.click(screen.getByRole('button', { name: 'Tại chỗ' }));
  expect(screen.queryByLabelText('Chọn bàn')).toBeNull();
  await user.click(await screen.findByRole('button', { name: /Espresso/ }));
  await user.click(screen.getByRole('button', { name: 'Thu tiền' }));
  await screen.findByRole('heading', { name: /Thu tiền đơn A101/ });
  expect(payload).toMatchObject({ channel: 'DINE_IN' });
  expect(payload).not.toHaveProperty('tableId');
});

it('chưa mở ca vẫn tạo đơn mang đi được và dùng cùng Idempotency-Key', async () => {
  const keys: string[] = [];
  server.use(
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json(null)),
    http.get('*/api/pos/tables', () => HttpResponse.json([])),
    http.get('*/api/menu/categories', () => HttpResponse.json([{ id: 1, name: 'Cà phê', description: null, imageUrl: null }])),
    http.get('*/api/menu/products', () =>
      HttpResponse.json({
        items: [{ id: 1, sku: 'CF1', name: 'Espresso', description: null, imageUrl: null, badge: null, status: 'ACTIVE', categoryId: 1, categoryName: 'Cà phê', variants: [{ id: 11, name: 'M', price: 45000 }] }],
        page: 0,
        size: 50,
        total: 1,
      }),
    ),
    http.post('*/api/pos/orders', async ({ request }) => {
      keys.push(request.headers.get('Idempotency-Key') ?? '');
      return HttpResponse.json({
        id: 101, code: 'A101', channel: 'TAKEAWAY', source: 'POS', status: 'PENDING', paymentStatus: 'UNPAID',
        tableId: null, tableCode: null, queueNumber: 1, customerId: null, guestName: null,
        subtotal: 45000, discountAmount: 0, total: 45000, createdAt: '2026-12-02T01:00:00Z',
        completedAt: null, note: null, items: [], warnings: [], payments: [],
      }, { status: 201 });
    }),
    http.get('*/api/pos/orders/101', () =>
      HttpResponse.json({
        id: 101, code: 'A101', channel: 'TAKEAWAY', source: 'POS', status: 'PENDING', paymentStatus: 'UNPAID',
        tableId: null, tableCode: null, queueNumber: 1, customerId: null, guestName: null,
        subtotal: 45000, discountAmount: 0, total: 45000, createdAt: '2026-12-02T01:00:00Z',
        completedAt: null, note: null, items: [], warnings: [], payments: [],
      }),
    ),
  );

  renderPos('/pos');
  const user = userEvent.setup();
  expect(await screen.findByText('Chưa mở ca két')).toBeTruthy();

  await user.click(screen.getByRole('button', { name: 'Mang đi' }));
  await user.click(await screen.findByRole('button', { name: /Espresso/ }));
  await user.click(screen.getByRole('button', { name: 'Thu tiền' }));

  expect(await screen.findByRole('heading', { name: /Thu tiền đơn A101/ })).toBeTruthy();
  expect(keys).toHaveLength(1);
  expect(keys[0]).toMatch(/^[0-9a-f-]{36}$/i);
});

it('tính tiền thối trên POS Pay, khóa nút khi thiếu tiền và chốt ca mù không lộ số phải có', async () => {
  server.use(
    http.get('*/api/pos/cash-shifts/current', () =>
      HttpResponse.json({
        id: 9, register: 'POS-1', status: 'OPEN', openedBy: 2, openedAt: '2026-12-02T00:00:00Z',
        openingCash: 500000, closedBy: null, closedAt: null, expectedCash: 555000,
        countedCash: null, difference: null, reason: null, leftForNext: null, approvedBy: null,
        approvedAt: null, cashSales: 55000, cashRefunds: 0,
      }),
    ),
    // Hợp đồng hóa đơn: số còn phải thu do máy chủ tính (remainingAmount)
    http.get('*/api/pos/orders/88/invoice', () =>
      HttpResponse.json({ orderId: 88, total: 55000, paidTotal: 0, refundedTotal: 0, netPaidTotal: 0, remainingAmount: 55000, items: [], discounts: [], payments: [] }),
    ),
    http.get('*/api/pos/orders/88', () =>
      HttpResponse.json({
        id: 88, code: 'A088', channel: 'DINE_IN', source: 'POS', status: 'CONFIRMED', paymentStatus: 'UNPAID',
        tableId: 1, tableCode: 'T1', queueNumber: null, customerId: null, guestName: null,
        subtotal: 55000, discountAmount: 0, total: 55000, createdAt: '2026-12-02T01:00:00Z',
        completedAt: null, note: null, items: [], payments: [],
      }),
    ),
    http.post('*/api/pos/cash-shifts/9/close', () =>
      HttpResponse.json({
        id: 9, register: 'POS-1', status: 'CLOSED', openedBy: 2, openedAt: '2026-12-02T00:00:00Z',
        openingCash: 500000, closedBy: 2, closedAt: '2026-12-02T08:00:00Z', expectedCash: 555000,
        countedCash: 500000, difference: -55000, reason: null, leftForNext: 0, approvedBy: null,
        approvedAt: null, cashSales: 55000, cashRefunds: 0,
      }),
    ),
  );

  renderPos('/pos/pay/88');
  const user = userEvent.setup();
  const payBtn = await screen.findByRole('button', { name: /Xác nhận thu/ });
  expect((payBtn as HTMLButtonElement).disabled).toBe(true);

  const moneyInput = screen.getByLabelText('Tiền khách đưa');
  await user.clear(moneyInput);
  await user.type(moneyInput, '100000');
  expect(screen.getByText(/45\.000/)).toBeTruthy();
  expect((payBtn as HTMLButtonElement).disabled).toBe(false);

  // Chốt ca mù: không hiển thị 555.000 trước khi xác nhận chốt ca
  renderPos('/pos/close-shift');
  await screen.findByRole('heading', { name: /Chốt ca · Kiểm đếm tiền mặt/ });
  expect(screen.queryByText(/555\.000/)).toBeNull();

  await user.type(screen.getByLabelText(/Số tờ 500\.000/), '1');
  await user.click(screen.getByRole('button', { name: 'Xác nhận chốt ca' }));
  expect(await screen.findByText(/Tiền hệ thống phải có/)).toBeTruthy();
  expect(screen.getByText(/555\.000/)).toBeTruthy();
});
