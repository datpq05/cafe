import { afterEach, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { AppRoutes } from '../../app/router';
import { server } from '../../test/msw';
import { useCart } from '../../stores/cart';
import { useCustomerSession } from '../../stores/customerSession';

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
  useCart.getState().clear();
  useCustomerSession.getState().logout();
  useCustomerSession.getState().setQrTable(null);
  useCustomerSession.getState().setLastGuestToken(null);
  window.localStorage.clear();
  window.sessionStorage.clear();
});

const latteProduct = {
  id: 1,
  sku: 'CF1',
  name: 'Artisan Latte',
  description: null,
  imageUrl: null,
  badge: 'BEST',
  status: 'ACTIVE',
  categoryId: 1,
  categoryName: 'Cà phê',
  variants: [{ id: 10, name: 'M', price: 55000 }],
};

it('khóa nút đặt khi giỏ trống và xác nhận QR bàn', async () => {
  server.use(
    http.get('*/api/public/tables/qr-123', () => HttpResponse.json({ code: 'B02', area: 'Tầng 1' })),
    http.get('*/api/public/tables/qr-bad', () => HttpResponse.json({ message: 'Bàn không tồn tại' }, { status: 404 })),
  );

  renderAt('/t/qr-123');
  expect(await screen.findByText(/Bàn B02 · Tầng 1/)).toBeTruthy();

  renderAt('/checkout');
  const submitBtn = screen.getByRole('button', { name: 'Xác nhận đặt món' });
  expect((submitBtn as HTMLButtonElement).disabled).toBe(true);
});

it('xử lý PRICE_CHANGED khi đặt món, ẩn trả tại quầy với TAKEAWAY, và return VNPAY chỉ tin máy chủ', async () => {
  let priceCall = 0;
  let createAttempt = 0;
  const guestToken = '11111111-1111-4111-8111-111111111111';

  server.use(
    http.get('*/api/menu/products/1', () => {
      priceCall++;
      return HttpResponse.json({
        ...latteProduct,
        variants: [{ id: 10, name: 'M', price: priceCall === 1 ? 55000 : 60000 }],
      });
    }),
    http.post('*/api/public/orders', () => {
      createAttempt++;
      if (createAttempt === 1) {
        return HttpResponse.json({ code: 'PRICE_CHANGED', message: 'Giá món vừa đổi thành 60.000đ' }, { status: 409 });
      }
      return HttpResponse.json(
        {
          guestToken,
          code: 'A1001',
          channel: 'TAKEAWAY',
          source: 'WEB',
          status: 'PENDING',
          paymentStatus: 'UNPAID',
          tableCode: null,
          queueNumber: 12,
          ordersAhead: 1,
          pickupAt: null,
          subtotal: 60000,
          discountAmount: 0,
          total: 60000,
          createdAt: '2026-12-02T01:00:00Z',
          items: [],
        },
        { status: 201 },
      );
    }),
    http.get(`*/api/public/orders/${guestToken}`, () =>
      HttpResponse.json({
        guestToken,
        code: 'A1001',
        channel: 'TAKEAWAY',
        source: 'WEB',
        status: 'PENDING',
        paymentStatus: 'PENDING',
        tableCode: null,
        queueNumber: 12,
        ordersAhead: 1,
        pickupAt: null,
        subtotal: 60000,
        discountAmount: 0,
        total: 60000,
        createdAt: '2026-12-02T01:00:00Z',
        items: [],
      }),
    ),
  );

  useCart.getState().add({ productId: 1, variantId: 10, optionIds: [], quantity: 1, notes: '' });
  renderAt('/checkout');
  const user = userEvent.setup();

  await user.type(await screen.findByLabelText(/Số điện thoại/), '0901234567');
  const btn = await screen.findByRole('button', { name: 'Xác nhận đặt món' });
  await user.click(btn);
  expect(await screen.findByText(/Giá món vừa đổi thành 60\.000đ/)).toBeTruthy();

  await user.click(screen.getByRole('button', { name: 'Xác nhận đặt theo giá mới' }));
  expect(await screen.findByText(/Xác nhận & Thanh toán đơn A1001/)).toBeTruthy();
  expect(screen.queryByRole('button', { name: /Trả tại quầy sau/ })).toBeNull();
  expect(screen.getByRole('button', { name: /Thanh toán MoMo \/ VNPAY/ })).toBeTruthy();

  // Trang return không được hiển thị "Đã thanh toán" khi server trả PENDING dù URL có status=PAID
  renderAt(`/pay/return?status=PAID&guestToken=${guestToken}`);
  expect(await screen.findByText('Đang chờ máy chủ xác nhận')).toBeTruthy();
  expect(screen.queryByText('Đã thanh toán')).toBeNull();
});
