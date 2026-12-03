import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';
import { PosPayPage } from './PosPayPage';

afterEach(() => useSession.getState().logout());
it('tạo khách với email và hiển thị khách chưa kích hoạt', async () => {
  const customer = { id: 7, fullName: 'An', phone: '0901234567', email: 'an@example.com', activated: false, registeredByStaff: true, hasPassword: false, pointsBalance: 0, tierName: 'Đồng', tierDiscountPercent: 0 };
  let body: unknown; let created = false; let customerId: number | null = null;
  server.use(
    http.get('*/api/pos/orders/99', () => HttpResponse.json({ id: 99, code: 'A099', status: 'CONFIRMED', paymentStatus: 'UNPAID', customerId, subtotal: 0, discountAmount: 0, total: 0, items: [] })),
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json(null)),
    http.get('*/api/public/payment-gateways', () => HttpResponse.json([])),
    http.get('*/api/pos/orders/99/invoice', () => HttpResponse.json({ pointsUsed: 0, pointsDiscount: 0, discounts: [] })),
    http.get('*/api/pos/orders/99/promotions/available', () => HttpResponse.json([])),
    http.get('*/api/pos/customers', () => HttpResponse.json(created ? [customer] : [])),
    http.post('*/api/pos/customers', async ({ request }) => { body = await request.json(); created = true; return HttpResponse.json(customer); }),
    http.put('*/api/pos/orders/99/customer', async ({ request }) => {
      customerId = (await request.json() as { customerId: number }).customerId;
      return HttpResponse.json({ id: 99, customerId });
    }),
  );
  useSession.getState().start({ accessToken: 'test', expiresAt: '2099-01-01T00:00:00Z', employee: { id: 1, code: 'TN', fullName: 'Thu ngân', position: 'Thu ngân', permissions: ['ORDER_CREATE', 'ORDER_PAYMENT'] } });
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><MemoryRouter initialEntries={['/pos/pay/99']}><Routes><Route path="/pos/pay/:id" element={<PosPayPage />} /></Routes></MemoryRouter></QueryClientProvider>);
  const user = userEvent.setup(); await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.click(screen.getByRole('button', { name: 'Tạo khách' })); await user.type(screen.getByLabelText('Số điện thoại khách mới'), '0901234567'); await user.type(screen.getByLabelText('Tên khách mới'), 'An'); await user.type(screen.getByLabelText('Email khách mới (không bắt buộc)'), 'an@example.com'); await user.click(screen.getByRole('button', { name: 'Xác nhận tạo khách' }));
  await waitFor(() => expect(body).toEqual({ fullName: 'An', phone: '0901234567', email: 'an@example.com' }));
  expect(await screen.findByText('Chưa kích hoạt')).toBeTruthy();
  expect(screen.queryByRole('button', { name: /Gắn An/ })).toBeNull();
  expect(screen.queryByRole('button', { name: 'Tìm khách' })).toBeNull();
  expect(screen.queryByRole('button', { name: 'Tạo khách' })).toBeNull();
});

function setupLinkedCustomer(activated = false) {
  let customer = { id: 7, fullName: 'An', phone: '0901234567', email: null as string | null, activated, registeredByStaff: true, pointsBalance: 0, tierName: 'Đồng', tierDiscountPercent: 0 };
  const calls: unknown[] = [];
  server.use(
    http.get('*/api/pos/orders/99', () => HttpResponse.json({ id: 99, code: 'A099', status: 'CONFIRMED', paymentStatus: 'UNPAID', customerId: 7, subtotal: 0, discountAmount: 0, total: 0, items: [] })),
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json(null)),
    http.get('*/api/public/payment-gateways', () => HttpResponse.json([])),
    http.get('*/api/pos/orders/99/invoice', () => HttpResponse.json({ pointsUsed: 0, pointsDiscount: 0, discounts: [] })),
    http.get('*/api/pos/orders/99/promotions/available', () => HttpResponse.json([])),
    http.get('*/api/pos/customers', () => HttpResponse.json([customer])),
    http.put('*/api/pos/customers/7/email', async ({ request }) => {
      const body = await request.json() as { email: string };
      calls.push(body);
      customer = { ...customer, email: body.email };
      return HttpResponse.json(customer);
    }),
    http.post('*/api/pos/customers/7/activation/resend', async ({ request }) => {
      calls.push(await request.text());
      return HttpResponse.json({ sent: true, expiresInSeconds: 600, maskedEmail: 'an***@example.com' }, { status: 202 });
    }),
  );
  useSession.getState().start({ accessToken: 'test', expiresAt: '2099-01-01T00:00:00Z', employee: { id: 1, code: 'TN', fullName: 'Thu ngân', position: 'Thu ngân', permissions: ['ORDER_CREATE', 'ORDER_PAYMENT'] } });
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><MemoryRouter initialEntries={['/pos/pay/99']}><Routes><Route path="/pos/pay/:id" element={<PosPayPage />} /></Routes></MemoryRouter></QueryClientProvider>);
  return calls;
}

it('kiểm tra email, cập nhật khách chưa kích hoạt và gửi lại mã', async () => {
  const calls = setupLinkedCustomer();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.click(await screen.findByRole('button', { name: 'Thêm/sửa email' }));
  const dialog = screen.getByRole('dialog', { name: 'Thêm/sửa email' });
  const email = within(dialog).getByLabelText('Email kích hoạt');
  await user.type(email, 'sai');
  await user.click(within(dialog).getByRole('button', { name: 'Lưu và gửi email kích hoạt' }));
  expect((await within(dialog).findByRole('alert')).textContent).toContain('Email không hợp lệ');
  expect(calls).toHaveLength(0);
  await user.clear(email);
  await user.type(email, 'an@example.com');
  await user.click(within(dialog).getByRole('button', { name: 'Lưu và gửi email kích hoạt' }));
  expect(await screen.findByText('Đã cập nhật email và gửi email kích hoạt.')).toBeTruthy();
  expect(calls).toContainEqual({ email: 'an@example.com' });
  await waitFor(() => expect((screen.getByRole('button', { name: 'Gửi lại email kích hoạt' }) as HTMLButtonElement).disabled).toBe(false));
  await user.click(screen.getByRole('button', { name: 'Gửi lại email kích hoạt' }));
  expect(await screen.findByText('Đã gửi email kích hoạt tới an***@example.com.')).toBeTruthy();
  expect(calls).toContain('');
});

it('không cho sửa email khách đã kích hoạt', async () => {
  setupLinkedCustomer(true);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await screen.findByRole('button', { name: 'Gỡ khách' });
  expect(screen.queryByRole('button', { name: 'Thêm/sửa email' })).toBeNull();
});

it('hiện lỗi email trùng từ máy chủ trong modal', async () => {
  setupLinkedCustomer();
  server.use(http.put('*/api/pos/customers/7/email', () => HttpResponse.json({ code: 'EMAIL_IN_USE', message: 'conflict' }, { status: 409 })));
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.click(await screen.findByRole('button', { name: 'Thêm/sửa email' }));
  const dialog = screen.getByRole('dialog', { name: 'Thêm/sửa email' });
  await user.type(within(dialog).getByLabelText('Email kích hoạt'), 'an@example.com');
  await user.click(within(dialog).getByRole('button', { name: 'Lưu và gửi email kích hoạt' }));
  expect((await within(dialog).findByRole('alert')).textContent).toContain('Email đã được sử dụng');
});
