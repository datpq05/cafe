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
  window.localStorage.clear();
  window.sessionStorage.clear();
});

const customerProfile = {
  id: 7,
  fullName: 'Khách Vàng',
  phone: '0901234567',
  email: null,
  avatarUrl: null,
  birthday: null,
  address: null,
  taxCode: null,
  companyName: null,
  pointsBalance: 120,
  totalSpent: 3000000,
  tierCode: 'GOLD',
  tierName: 'Vàng',
  tierDiscountPercent: 5,
  active: true,
  hasPassword: true,
};

it('đăng nhập OTP hiện lỗi sai OTP rồi xác nhận thành công, và đổi quà thành công', async () => {
  server.use(
    http.post('*/api/customer/auth/otp', () => HttpResponse.json({ sent: true, expiresInSeconds: 60 })),
    http.post('*/api/customer/auth/otp/verify', async ({ request }) => {
      const body = (await request.json()) as { otp: string };
      if (body.otp !== '123456') {
        return HttpResponse.json({ message: 'Mã OTP không đúng' }, { status: 400 });
      }
      return HttpResponse.json({
        accessToken: 'cust-tok',
        expiresAt: '2099-01-01T00:00:00Z',
        customer: customerProfile,
      });
    }),
    http.get('*/api/customer/loyalty', () =>
      HttpResponse.json({
        pointsBalance: 120,
        totalSpent: 3000000,
        currentTier: { id: 3, code: 'GOLD', name: 'Vàng', minSpent: 2500000, discountPercent: 5 },
        nextTier: { id: 4, code: 'PLATINUM', name: 'Bạch kim', minSpent: 5000000, discountPercent: 5 },
        amountToNextTier: 2000000,
      }),
    ),
    http.get('*/api/customer/rewards', () =>
      HttpResponse.json([{ id: 5, name: 'Giảm 20k', kind: 'FIXED', pointsCost: 50, value: 20000, validDays: 30, active: true }]),
    ),
    http.get('*/api/customer/vouchers', () => HttpResponse.json([])),
    http.get('*/api/customer/loyalty/history', () => HttpResponse.json([])),
    http.post('*/api/customer/rewards/5/redeem', () =>
      HttpResponse.json({
        id: 99,
        rewardId: 5,
        rewardName: 'Giảm 20k',
        rewardKind: 'FIXED',
        rewardValue: 20000,
        code: '99999999-9999-4999-8999-999999999999',
        expiresAt: '2099-01-01T00:00:00Z',
        usedOrderId: null,
        usedAt: null,
        createdAt: '2026-12-02T00:00:00Z',
      }, { status: 201 }),
    ),
  );

  renderAt('/login?redirect=/loyalty');
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('Số điện thoại'), '0901234567');
  await user.click(screen.getByRole('button', { name: 'Gửi mã OTP' }));
  expect(await screen.findByLabelText('Mã OTP')).toBeTruthy();

  await user.type(screen.getByLabelText('Mã OTP'), '000000');
  await user.click(screen.getByRole('button', { name: 'Xác nhận OTP' }));
  expect(await screen.findByText('Mã OTP không đúng')).toBeTruthy();

  await user.clear(screen.getByLabelText('Mã OTP'));
  await user.type(screen.getByLabelText('Mã OTP'), '123456');
  await user.click(screen.getByRole('button', { name: 'Xác nhận OTP' }));

  expect(await screen.findByText('120 điểm')).toBeTruthy();
  await user.click(await screen.findByRole('button', { name: 'Đổi quà' }));
  expect(await screen.findByText(/Đã đổi quà thành công/)).toBeTruthy();
});

it('đặt lại đơn cũ thêm món còn và liệt kê món hết', async () => {
  useCustomerSession.getState().login({
    accessToken: 'cust-tok',
    expiresAt: '2099-01-01T00:00:00Z',
    customer: customerProfile,
  });

  server.use(
    http.get('*/api/customer/orders', () =>
      HttpResponse.json([
        {
          id: 50,
          code: 'A050',
          channel: 'TAKEAWAY',
          source: 'WEB',
          status: 'COMPLETED',
          paymentStatus: 'PAID',
          tableId: null,
          tableCode: null,
          queueNumber: 5,
          customerId: 7,
          guestName: null,
          subtotal: 95000,
          discountAmount: 0,
          total: 95000,
          createdAt: '2026-12-01T10:00:00Z',
          completedAt: '2026-12-01T10:15:00Z',
          note: null,
          items: [
            { id: 1, variantId: 10, productName: 'Latte', variantName: 'M', station: 'BAR', quantity: 1, basePrice: 55000, optionsPrice: 0, lineTotal: 55000, kitchenStatus: 'SERVED', note: null, options: [] },
            { id: 2, variantId: 20, productName: 'Bánh sừng trâu', variantName: 'M', station: 'BAKERY', quantity: 1, basePrice: 40000, optionsPrice: 0, lineTotal: 40000, kitchenStatus: 'SERVED', note: null, options: [] },
          ],
        },
      ]),
    ),
    http.get('*/api/menu/products', () =>
      HttpResponse.json({
        items: [
          { id: 1, sku: 'CF1', name: 'Latte', description: null, imageUrl: null, badge: null, status: 'ACTIVE', categoryId: 1, categoryName: 'Cà phê', variants: [{ id: 10, name: 'M', price: 55000 }] },
          { id: 2, sku: 'BK1', name: 'Bánh sừng trâu', description: null, imageUrl: null, badge: null, status: 'SOLD_OUT', categoryId: 2, categoryName: 'Bánh', variants: [{ id: 20, name: 'M', price: 40000 }] },
        ],
        page: 0,
        size: 100,
        total: 2,
      }),
    ),
  );

  renderAt('/orders');
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Đặt lại' }));
  expect(await screen.findByText(/Món tạm hết không thêm được: Bánh sừng trâu \(M\)/)).toBeTruthy();
  expect(useCart.getState().cartItems).toHaveLength(1);
  expect(useCart.getState().cartItems[0].variantId).toBe(10);
});
