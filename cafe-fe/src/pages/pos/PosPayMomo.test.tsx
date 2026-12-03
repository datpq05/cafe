import { afterEach, expect, it, vi } from 'vitest';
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
    id: 2,
    code: 'TN1',
    fullName: 'Thu ngân',
    position: 'Thu ngân',
    permissions: ['ORDER_CREATE', 'ORDER_PAYMENT', 'CASH_SHIFT', 'ORDER_DISCOUNT', 'ORDER_REFUND'],
  },
};

afterEach(() => {
  useSession.getState().logout();
  vi.restoreAllMocks();
});

it('cho phép thu ngân tạo MoMo QR và hủy chờ MoMo trên POS Pay', async () => {
  let cancelledId = 0;
  const replace = vi.fn();
  const popup = { opener: window, closed: false, location: { replace }, close: vi.fn() };
  const open = vi.spyOn(window, 'open').mockReturnValue(popup as unknown as Window);
  server.use(
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json(null)),
    http.get('*/api/public/payment-gateways', () =>
      HttpResponse.json([
        { provider: 'VNPAY', name: 'VNPAY', minAmount: 5000, maxAmount: 1000000000 },
        { provider: 'MOMO', name: 'MoMo', minAmount: 1000, maxAmount: 50000000 },
      ]),
    ),
    // Hợp đồng hóa đơn: số còn phải thu do máy chủ tính (remainingAmount)
    http.get('*/api/pos/orders/99/invoice', () =>
      HttpResponse.json({ orderId: 99, total: 189800, paidTotal: 0, refundedTotal: 0, netPaidTotal: 0, remainingAmount: 189800, items: [], discounts: [], payments: [] }),
    ),
    http.get('*/api/pos/orders/99', () =>
      HttpResponse.json({
        id: 99,
        code: 'A099',
        channel: 'TAKEAWAY',
        source: 'POS',
        status: 'CONFIRMED',
        paymentStatus: 'UNPAID',
        tableId: null,
        tableCode: null,
        queueNumber: 9,
        customerId: null,
        guestName: null,
        subtotal: 189800,
        discountAmount: 0,
        total: 189800,
        createdAt: '2026-12-02T01:00:00Z',
        completedAt: null,
        note: null,
        items: [],
        warnings: [],
        payments: [
          {
            id: 1,
            method: 'CASH',
            amount: 100000,
            status: 'PAID',
            provider: null,
            providerTxnRef: null,
            paidAt: '2026-12-02T01:05:00Z',
          },
        ],
      }),
    ),
    http.post('*/api/pos/orders/99/momo', () =>
      HttpResponse.json(
        {
          paymentId: 55,
          orderId: 99,
          orderCode: 'A099',
          txnRef: 'MM-A099-1',
          amount: 89800,
          paymentUrl: 'https://test-payment.momo.vn/pay/MM-A099-1',
          qrCodeUrl: 'https://test-payment.momo.vn/qr/MM-A099-1',
          expiresAt: '2026-12-02T01:20:00Z',
          provider: 'MOMO',
        },
        { status: 201 },
      ),
    ),
    http.post('*/api/pos/payments/55/cancel', () => {
      cancelledId = 55;
      return HttpResponse.json({
        id: 55,
        orderId: 99,
        method: 'BANK_QR',
        amount: 89800,
        tendered: null,
        status: 'FAILED',
        provider: 'MOMO',
        providerTxnRef: 'MM-A099-1',
        externalRef: null,
        paidAt: null,
        createdAt: '2026-12-02T01:06:00Z',
        orderStatus: 'CONFIRMED',
        orderPaymentStatus: 'FAILED',
        refunds: [],
      });
    }),
  );

  useSession.getState().start(staffSession);
  render(
    <Providers>
      <MemoryRouter initialEntries={['/pos/pay/99']}>
        <AppRoutes />
      </MemoryRouter>
    </Providers>,
  );

  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Tiếp tục thanh toán' }));
  const momoTab = await screen.findByRole('tab', { name: 'MoMo QR' });
  await user.click(momoTab);

  const createBtn = await screen.findByRole('button', { name: 'Tạo mã thanh toán MoMo' });
  await user.click(createBtn);

  expect(await screen.findByText(/Đang chờ khách thanh toán MoMo mã MM-A099-1/)).toBeTruthy();
  expect(open).toHaveBeenCalledWith('', '_blank');
  expect(replace).toHaveBeenCalledWith('https://test-payment.momo.vn/pay/MM-A099-1');
  expect(popup.opener).toBeNull();
  expect(JSON.parse(localStorage.getItem('artisan.pos.payment-return.MM-A099-1')!).orderId).toBe(99);
  expect(screen.getByRole('link', { name: 'Mở trang MoMo' })).toBeTruthy();

  const cancelBtn = screen.getByRole('button', { name: 'Hủy chờ MoMo' });
  await user.click(cancelBtn);
  expect(cancelledId).toBe(55);
  expect(await screen.findByRole('button', { name: 'Tạo mã thanh toán MoMo' })).toBeTruthy();
});
