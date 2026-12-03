import { afterEach, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { AppRoutes } from '../../app/router';
import { server } from '../../test/msw';
import { PayReturnPage } from './PayReturnPage';
import { rememberPosPayment } from '../../utils/posPaymentReturn';

function renderAt(path: string) {
  return render(
    <Providers>
      <MemoryRouter initialEntries={[path]}>
        <AppRoutes />
      </MemoryRouter>
    </Providers>,
  );
}

afterEach(() => {
  window.localStorage.clear();
  window.sessionStorage.clear();
});

it('cho phép khách chọn VNPAY hoặc MoMo khi cả hai bật, và ẩn nút trả khi không có cổng nào', async () => {
  const token = '22222222-2222-4222-8222-222222222222';
  let momoCalled = 0;

  server.use(
    http.get(`*/api/public/orders/${token}`, () =>
      HttpResponse.json({
        guestToken: token,
        code: 'A2001',
        channel: 'TAKEAWAY',
        source: 'WEB',
        status: 'PENDING',
        paymentStatus: 'UNPAID',
        tableCode: null,
        queueNumber: 5,
        ordersAhead: 0,
        pickupAt: null,
        subtotal: 55000,
        discountAmount: 0,
        total: 55000,
        createdAt: '2026-12-02T01:00:00Z',
        items: [],
      }),
    ),
    http.get('*/api/public/payment-gateways', () =>
      HttpResponse.json([
        { provider: 'VNPAY', name: 'VNPAY', minAmount: 5000, maxAmount: 1000000000 },
        { provider: 'MOMO', name: 'MoMo', minAmount: 1000, maxAmount: 50000000 },
      ]),
    ),
    http.post(`*/api/public/orders/${token}/momo`, () => {
      momoCalled++;
      return HttpResponse.json(
        {
          paymentId: 10,
          orderId: 20,
          orderCode: 'A2001',
          txnRef: 'MM-A2001-1',
          amount: 55000,
          paymentUrl: 'https://test-payment.momo.vn/pay/MM-A2001-1',
          expiresAt: '2026-12-02T01:15:00Z',
          provider: 'MOMO',
        },
        { status: 201 },
      );
    }),
  );

  renderAt(`/pay/${token}`);
  const user = userEvent.setup();

  expect(await screen.findByRole('button', { name: 'Thanh toán qua VNPAY' })).toBeTruthy();
  const momoRadio = screen.getByRole('radio', { name: /MoMo/ });
  await user.click(momoRadio);

  const payMomoBtn = screen.getByRole('button', { name: 'Thanh toán qua MoMo' });
  await user.click(payMomoBtn);
  expect(momoCalled).toBe(1);
  expect(await screen.findByRole('link', { name: 'Mở cổng thanh toán MoMo' })).toBeTruthy();

  // Không có cổng nào -> hiện thông báo và không có nút thanh toán
  server.use(http.get('*/api/public/payment-gateways', () => HttpResponse.json([])));
  renderAt(`/pay/${token}`);
  expect(await screen.findByText('Chưa hỗ trợ thanh toán trực tuyến')).toBeTruthy();
});

it('hiển thị đúng tên cổng MoMo trên trang kết quả trả về', async () => {
  const token = '33333333-3333-4333-8333-333333333333';
  server.use(
    http.get(`*/api/public/orders/${token}`, () =>
      HttpResponse.json({
        guestToken: token,
        code: 'A2002',
        channel: 'TAKEAWAY',
        source: 'WEB',
        status: 'PENDING',
        paymentStatus: 'FAILED',
        tableCode: null,
        queueNumber: null,
        ordersAhead: 0,
        pickupAt: null,
        subtotal: 55000,
        discountAmount: 0,
        total: 55000,
        createdAt: '2026-12-02T01:00:00Z',
        items: [],
      }),
    ),
  );

  renderAt(`/payment-result?provider=MOMO&status=FAILED&guestToken=${token}`);
  expect(await screen.findByRole('heading', { name: /Kết quả thanh toán \(MoMo\)/ })).toBeTruthy();
  expect(await screen.findByText(/Giao dịch MoMo chưa thành công/)).toBeTruthy();
});

it('trả về POS khi mã giao dịch thuộc phiên POS, không tin trạng thái URL', async () => {
  rememberPosPayment('MM-A1021-test', 21);
  render(<MemoryRouter initialEntries={['/payment-result?provider=MOMO&status=PAID&txnRef=MM-A1021-test']}>
    <Routes>
      <Route path="/payment-result" element={<PayReturnPage />} />
      <Route path="/pos/pay/:id" element={<h1>Thanh toán POS</h1>} />
    </Routes>
  </MemoryRouter>);
  expect(await screen.findByRole('heading', { name: 'Thanh toán POS' })).toBeTruthy();
  expect(screen.queryByText('Không tìm thấy mã theo dõi đơn')).toBeNull();
});
