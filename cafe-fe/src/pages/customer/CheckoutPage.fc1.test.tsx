import { afterEach, expect, it } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { useCart } from '../../stores/cart';
import { useCustomerSession } from '../../stores/customerSession';
import { CheckoutPage } from './CheckoutPage';
import { CartContents } from '../../features/menu/CartContents';
import type { CartQuoteRequest } from '../../types/menu';

const product = { id: 12, name: 'Latte', status: 'ACTIVE', availableForSale: true,
  variants: [{ id: 42, name: 'M', price: 55000 }], optionGroups: [] };
const quote = { items: [{ variantId: 42, quantity: 1, unitPrice: 67000, lineTotal: 67000 }],
  subtotal: 67000, promotionDiscount: 10000, pointsDiscount: 1000, total: 56000, warnings: [] };
function cart() {
  useCart.getState().add({ productId: 12, variantId: 42, quantity: 1, optionIds: [18],
    optionLabels: ['50% đường', 'Ít đá'], notes: '' });
  server.use(http.get('*/api/menu/products/12', () => HttpResponse.json(product)));
}
function show(node = <CheckoutPage />) {
  render(<Providers><MemoryRouter>{node}</MemoryRouter></Providers>);
}
function login() {
  useCustomerSession.getState().login({
    accessToken: 'customer-fc1', expiresAt: '2099-01-01T00:00:00Z',
    customer: { id: 1, fullName: 'Khách thử', phone: null, email: null, avatarUrl: null,
      birthday: null, address: null, taxCode: null, companyName: null,
      pointsBalance: 100, totalSpent: 0, tierCode: 'BRONZE', tierName: 'Đồng',
      tierDiscountPercent: 0, active: true, hasPassword: true },
  });
}
afterEach(() => {
  useCart.getState().clear();
  useCustomerSession.getState().logout();
  useCustomerSession.getState().setQrTable(null);
});

it('giỏ có tùy chọn lấy tổng từ quote, không cộng giá biến thể/phụ thu tại FE', async () => {
  cart();
  server.use(http.post('*/api/public/quote', () => HttpResponse.json(quote)));
  show(<CartContents />);
  expect(await screen.findByText(/Tạm tính: 56.000/)).toBeTruthy();
  expect(screen.getByText('Size M, 50% đường, Ít đá')).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Tiếp tục đặt món' })).toHaveProperty('disabled', false);
});

it('báo giá mã/điểm trước khi đặt, gửi cùng optionValueIds, expectedTotal, giờ lấy và tên ly', async () => {
  cart();
  login();
  const quotes: CartQuoteRequest[] = [];
  let payload: unknown;
  let key: string | null = null;
  let authorization: string | null = null;
  server.use(
    http.post('*/api/public/quote', async ({ request }) => {
      quotes.push(await request.json() as CartQuoteRequest);
      authorization = request.headers.get('Authorization');
      return HttpResponse.json(quote);
    }),
    http.post('*/api/public/orders', async ({ request }) => {
      payload = await request.json();
      key = request.headers.get('Idempotency-Key');
      return HttpResponse.json({ guestToken: 'guest-fc1', code: 'A017', channel: 'TAKEAWAY',
        subtotal: 67000, discountAmount: 11000, total: 56000, items: [] }, { status: 201 });
    }),
  );
  show();
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('Mã ưu đãi'), ' CAFE10 ');
  await user.type(screen.getByLabelText('Dùng X điểm'), '10');
  await user.type(screen.getByLabelText('Tên ghi trên ly'), ' My ');
  // datetime-local values represent the explicitly labelled Vietnam timezone.
  fireEvent.change(screen.getByLabelText('Giờ lấy món (giờ Việt Nam)'), { target: { value: '2099-12-03T12:00' } });
  await waitFor(() => expect(quotes.at(-1)).toMatchObject({ promotionCode: 'CAFE10', points: 10 }));
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận đặt món' })).toHaveProperty('disabled', false));
  expect(authorization).toBe('Bearer customer-fc1');
  await user.click(screen.getByRole('button', { name: 'Xác nhận đặt món' }));
  expect(await screen.findByText('Xác nhận & Thanh toán đơn A017')).toBeTruthy();
  expect(payload).toMatchObject({
    channel: 'TAKEAWAY', promotionCode: 'CAFE10', points: 10, expectedTotal: 56000,
    cupName: 'My', pickupAt: '2099-12-03T12:00:00+07:00',
    items: [{ variantId: 42, quantity: 1, optionValueIds: [18] }],
  });
  expect(key).toMatch(/^[0-9a-f-]{36}$/);
});

it('không cho đặt khi mã hết hạn; khách chưa đăng nhập không thấy ô điểm', async () => {
  cart();
  server.use(http.post('*/api/public/quote', () => HttpResponse.json({
    code: 'PROMO_EXPIRED', message: 'Mã ưu đãi đã hết hạn.',
  }, { status: 409 })));
  show();
  expect(screen.queryByLabelText('Dùng X điểm')).toBeNull();
  expect(await screen.findByRole('alert')).toHaveProperty('textContent', expect.stringContaining('Mã ưu đãi đã hết hạn.'));
  expect(screen.getByRole('button', { name: 'Xác nhận đặt món' })).toHaveProperty('disabled', true);
});

it('lỗi lúc tạo đơn hiển thị lời giải thích tiếng Việt từ máy chủ', async () => {
  cart();
  server.use(
    http.post('*/api/public/quote', () => HttpResponse.json(quote)),
    http.post('*/api/public/orders', () => HttpResponse.json({
      code: 'PRODUCT_OUTSIDE_SALE_WINDOW', message: 'Món Latte hiện ngoài giờ bán.',
    }, { status: 409 })),
  );
  show();
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận đặt món' })).toHaveProperty('disabled', false));
  await userEvent.type(screen.getByLabelText(/Số điện thoại/), '0901234567');
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận đặt món' }));
  expect(await screen.findByRole('alert')).toHaveProperty('textContent', 'Món Latte hiện ngoài giờ bán.');
});

it('bắt buộc nhập số điện thoại khi đặt món vãng lai', async () => {
  cart();
  let createdCount = 0;
  server.use(
    http.post('*/api/public/quote', () => HttpResponse.json(quote)),
    http.post('*/api/public/orders', () => {
      createdCount++;
      return HttpResponse.json({}, { status: 201 });
    }),
  );
  show();
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận đặt món' })).toHaveProperty('disabled', false));
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận đặt món' }));
  expect((await screen.findByRole('alert')).textContent).toContain('Vui lòng nhập số điện thoại để đặt món.');
  expect(createdCount).toBe(0);
});

it('QR báo giá đúng kênh tại chỗ và không gửi giờ lấy hoặc tên trên ly', async () => {
  cart();
  useCustomerSession.getState().setQrTable({ qrToken: 'qr-fc1', code: 'B01', area: 'Tầng 1' });
  let requestBody: CartQuoteRequest | undefined;
  let payload: Record<string, unknown> | undefined;
  server.use(
    http.post('*/api/public/quote', async ({ request }) => {
      requestBody = await request.json() as CartQuoteRequest;
      return HttpResponse.json(quote);
    }),
    http.post('*/api/public/orders', async ({ request }) => {
      payload = await request.json() as Record<string, unknown>;
      return HttpResponse.json({ guestToken: 'guest-qr', code: 'A018', channel: 'DINE_IN',
        subtotal: 67000, discountAmount: 11000, total: 56000, items: [] }, { status: 201 });
    }),
  );
  show();
  expect(screen.queryByLabelText('Giờ lấy món (giờ Việt Nam)')).toBeNull();
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận đặt món' })).toHaveProperty('disabled', false));
  expect(requestBody?.channel).toBe('DINE_IN');
  await userEvent.type(screen.getByLabelText(/Số điện thoại/), '0901234567');
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận đặt món' }));
  await screen.findByText('Xác nhận & Thanh toán đơn A018');
  expect(payload).toMatchObject({ channel: 'DINE_IN', qrToken: 'qr-fc1', guestPhone: '0901234567' });
  expect(payload).not.toHaveProperty('pickupAt');
  expect(payload).not.toHaveProperty('cupName');
});
