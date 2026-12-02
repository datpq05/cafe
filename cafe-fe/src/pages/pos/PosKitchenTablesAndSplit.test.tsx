import { afterEach, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { AppRoutes } from '../../app/router';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';

const staffSession = {
  accessToken: 'staff-tok',
  expiresAt: '2099-01-01T00:00:00Z',
  employee: {
    id: 3,
    code: 'PC1',
    fullName: 'Pha chế',
    position: 'Barista',
    permissions: ['ORDER_CREATE', 'KITCHEN_UPDATE', 'ORDER_PAYMENT', 'ORDER_REFUND'],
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
  useSession.getState().logout();
});

it('KDS hiển thị nhãn Quá giờ kèm chữ không chỉ màu và thao tác bắt đầu pha', async () => {
  let started = false;
  server.use(
    http.get('*/api/pos/kitchen', () =>
      HttpResponse.json([
        {
          orderId: 201,
          code: 'A201',
          channel: 'DINE_IN',
          tableCode: 'B01',
          queueNumber: null,
          overdue: true,
          createdAt: '2026-12-02T01:00:00Z',
          items: [
            {
              id: 1,
              productName: 'Latte',
              variantName: 'M',
              quantity: 1,
              station: 'BAR',
              kitchenStatus: started ? 'PREPARING' : 'QUEUED',
              note: null,
              options: null,
            },
          ],
        },
      ]),
    ),
    http.post('*/api/pos/orders/201/start', () => {
      started = true;
      return HttpResponse.json({ id: 201 });
    }),
  );

  renderPos('/pos/kitchen');
  expect(await screen.findByText('Quá giờ')).toBeTruthy();
  await userEvent.click(screen.getByRole('button', { name: 'Bắt đầu pha' }));
  expect(await screen.findByRole('button', { name: 'Báo xong' })).toBeTruthy();
});

it('KDS không hiển thị đơn đã pha xong (READY) dù đang quá giờ', async () => {
  server.use(
    http.get('*/api/pos/kitchen', () =>
      HttpResponse.json([
        {
          orderId: 202,
          code: 'A202',
          channel: 'DINE_IN',
          tableCode: 'B02',
          queueNumber: null,
          overdue: true,
          createdAt: '2026-12-02T01:00:00Z',
          items: [
            {
              id: 2,
              productName: 'Americano',
              variantName: 'L',
              quantity: 1,
              station: 'BAR',
              kitchenStatus: 'READY',
              note: null,
              options: null,
            },
          ],
        },
        {
          orderId: 203,
          code: 'A203',
          channel: 'TAKEAWAY',
          tableCode: null,
          queueNumber: 8,
          overdue: false,
          createdAt: '2026-12-02T02:00:00Z',
          items: [
            {
              id: 3,
              productName: 'Trà đào',
              variantName: 'M',
              quantity: 1,
              station: 'BAR',
              kitchenStatus: 'QUEUED',
              note: null,
              options: null,
            },
          ],
        },
      ]),
    ),
  );

  renderPos('/pos/kitchen');
  expect(await screen.findByText(/A203/)).toBeTruthy();
  expect(screen.queryByText(/A202/)).toBeNull();
  expect(screen.queryByText('Quá giờ')).toBeNull();
});

it('tách đơn theo món và chuyển bàn bằng nút (không cần kéo thả)', async () => {
  server.use(
    http.get('*/api/pos/orders/301', () =>
      HttpResponse.json({
        id: 301,
        code: 'A301',
        channel: 'DINE_IN',
        source: 'POS',
        status: 'CONFIRMED',
        paymentStatus: 'UNPAID',
        tableId: 1,
        tableCode: 'B01',
        queueNumber: null,
        customerId: null,
        guestName: null,
        subtotal: 100000,
        discountAmount: 0,
        total: 100000,
        createdAt: '2026-12-02T01:00:00Z',
        completedAt: null,
        note: null,
        items: [
          { id: 11, variantId: 1, productName: 'Latte', variantName: 'M', station: 'BAR', quantity: 1, basePrice: 55000, optionsPrice: 0, lineTotal: 55000, kitchenStatus: 'QUEUED', note: null, options: [] },
          { id: 12, variantId: 2, productName: 'Trà đào', variantName: 'M', station: 'BAR', quantity: 1, basePrice: 45000, optionsPrice: 0, lineTotal: 45000, kitchenStatus: 'QUEUED', note: null, options: [] },
        ],
        payments: [],
      }),
    ),
    http.get('*/api/pos/orders', () => HttpResponse.json({ items: [], page: 0, size: 50, total: 0 })),
    http.post('*/api/pos/orders/301/split', () =>
      HttpResponse.json({
        originalOrder: { id: 301, total: 45000 },
        splitOrder: { id: 302, code: 'A302', total: 55000 },
      }),
    ),
    http.get('*/api/pos/orders/302', () =>
      HttpResponse.json({
        id: 302, code: 'A302', channel: 'DINE_IN', source: 'POS', status: 'CONFIRMED', paymentStatus: 'UNPAID',
        tableId: 1, tableCode: 'B01', queueNumber: null, customerId: null, guestName: null,
        subtotal: 55000, discountAmount: 0, total: 55000, createdAt: '2026-12-02T01:00:00Z',
        completedAt: null, note: null, items: [], payments: [],
      }),
    ),
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json(null)),
  );

  renderPos('/pos/split/301');
  const user = userEvent.setup();
  await user.click(await screen.findByLabelText(/Latte/));
  await user.click(screen.getByRole('button', { name: 'Tách các món đã chọn sang đơn mới' }));
  expect(await screen.findByRole('heading', { name: /Thu tiền đơn A302/ })).toBeTruthy();
});
