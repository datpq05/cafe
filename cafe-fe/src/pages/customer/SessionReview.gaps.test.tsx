import { afterEach, expect, it } from 'vitest';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { useCustomerSession } from '../../stores/customerSession';
import { server } from '../../test/msw';
import { OrderHistoryPage } from './OrderHistoryPage';

afterEach(() => useCustomerSession.getState().logout());

it('không hiện lịch sử hoặc token A khi B đăng nhập và phản hồi đang chờ', async () => {
  let finish!: () => void;
  const waiting = new Promise<void>(resolve => { finish = resolve; });
  server.use(http.get('*/api/customer/orders', async ({ request }) => {
    if (request.headers.get('Authorization') === 'Bearer B') {
      await waiting;
      return HttpResponse.json([]);
    }
    return HttpResponse.json([{ id: 1, code: 'DON-RIENG-A', status: 'COMPLETED', paymentStatus: 'PAID', createdAt: '2026-12-02T10:00:00Z', total: 1000, items: [] }]);
  }));
  const login = (id: number, accessToken: string) => useCustomerSession.getState().login({
    accessToken, expiresAt: '2099-01-01T00:00:00Z', customer: { id } as never,
  });
  login(1, 'A');
  render(<Providers><MemoryRouter><OrderHistoryPage /></MemoryRouter></Providers>);
  expect(await screen.findByText(/DON-RIENG-A/)).toBeTruthy();
  act(() => {
    useCustomerSession.getState().setLastGuestToken('TOKEN-A');
    useCustomerSession.getState().logout();
    login(2, 'B');
  });
  expect(useCustomerSession.getState().lastGuestToken).toBeNull();
  expect(screen.queryByText(/DON-RIENG-A/)).toBeNull();
  await act(async () => finish());
  await waitFor(() => expect(screen.queryByText(/DON-RIENG-A/)).toBeNull());
});

it('chỉ hiển thị giảm bằng điểm khi máy chủ trả về', async () => {
  const order = { id: 1, code: 'A1', status: 'COMPLETED', paymentStatus: 'PAID', createdAt: '2026-12-02T10:00:00Z', subtotal: 50000, discountAmount: 0, pointsDiscount: 5000, total: 45000, items: [] };
  server.use(
    http.get('*/api/customer/orders', () => HttpResponse.json([order])),
    http.get('*/api/customer/orders/1', () => HttpResponse.json(order)),
  );
  useCustomerSession.getState().login({ accessToken: 'A', expiresAt: '2099-01-01T00:00:00Z', customer: { id: 1 } as never });
  render(<Providers><MemoryRouter><OrderHistoryPage /></MemoryRouter></Providers>);
  await userEvent.setup().click(await screen.findByRole('button', { name: 'Chi tiết' }));
  expect((await screen.findByText(/Giảm bằng điểm/)).textContent).toContain('5.000');
});
