import { afterEach, expect, it } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { useCustomerSession } from '../../stores/customerSession';
import { OrderHistoryPage } from './OrderHistoryPage';

afterEach(() => useCustomerSession.getState().logout());

it('tải chi tiết đơn riêng với phiên khách và hiển thị món, trạng thái, tổng', async () => {
  const order = { id: 1, code: 'A1', status: 'COMPLETED', paymentStatus: 'PAID', createdAt: '2026-12-02T10:00:00Z', subtotal: 50000, discountAmount: 0, total: 50000, items: [{ id: 2, quantity: 1, productName: 'Cà phê', variantName: 'M', lineTotal: 50000, options: [] }] };
  let authorization: string | null = null;
  server.use(
    http.get('*/api/customer/orders', () => HttpResponse.json([order])),
    http.get('*/api/customer/orders/1', ({ request }) => {
      authorization = request.headers.get('Authorization');
      return HttpResponse.json(order);
    }),
  );
  useCustomerSession.getState().login({ accessToken: 'customer-token', expiresAt: '2099-01-01T00:00:00Z', customer: {} as never });
  render(<Providers><MemoryRouter><OrderHistoryPage /></MemoryRouter></Providers>);
  expect(screen.queryByLabelText(/guestToken/i)).toBeNull();
  expect(screen.queryByRole('button', { name: 'Nhận đơn' })).toBeNull();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Chi tiết' }));
  const dialog = await screen.findByRole('dialog');
  expect(await within(dialog).findByText(/1 × Cà phê/)).toBeTruthy();
  expect(within(dialog).getByText('Trạng thái: Hoàn thành')).toBeTruthy();
  expect(within(dialog).getByText(/Tổng cộng:/).textContent).toContain('50.000');
  expect(authorization).toBe('Bearer customer-token');
});
