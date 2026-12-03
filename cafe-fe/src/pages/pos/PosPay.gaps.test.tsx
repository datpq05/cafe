import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';
import { PosPayPage } from './PosPayPage';

const customer = { id: 7, fullName: 'Khách thử', phone: '0900000000', pointsBalance: 240, tierName: 'Vàng', tierDiscountPercent: 5 };
const baseOrder = {
  id: 99, code: 'A099', status: 'CONFIRMED', paymentStatus: 'UNPAID', channel: 'DINE_IN',
  customerId: null as number | null, subtotal: 100000, discountAmount: 0, total: 100000, items: [], payments: [],
};

function setup() {
  let order = { ...baseOrder };
  let used = 0;
  let tier = false;
  const calls: { path: string; body: unknown }[] = [];
  server.use(
    http.get('*/api/pos/orders/99', () => HttpResponse.json(order)),
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json(null)),
    http.get('*/api/public/payment-gateways', () => HttpResponse.json([])),
    http.get('*/api/pos/orders/99/invoice', () => HttpResponse.json({
      pointsUsed: used, pointsDiscount: used ? 4000 : 0,
      discounts: tier ? [{ id: 1, kind: 'TIER', amount: 5000, reason: 'Hạng Vàng', promotionId: null }] : [],
    })),
    http.get('*/api/pos/customers', ({ request }) => {
      calls.push({ path: 'search', body: new URL(request.url).searchParams.get('q') });
      return HttpResponse.json([customer]);
    }),
    http.post('*/api/pos/customers', async ({ request }) => {
      calls.push({ path: 'create', body: await request.json() });
      return HttpResponse.json(customer, { status: 201 });
    }),
    http.put('*/api/pos/orders/99/customer', async ({ request }) => {
      const body = await request.json() as { customerId: number | null };
      calls.push({ path: 'attach', body });
      tier = body.customerId !== null;
      order = { ...order, customerId: body.customerId, discountAmount: tier ? 5000 : 0, total: tier ? 95000 : 100000 };
      return HttpResponse.json(order);
    }),
    http.get('*/api/pos/orders/99/promotions/available', () => HttpResponse.json([
      { id: 3, name: 'Giờ vàng', code: 'VANG', estimatedDiscount: 10000, best: true, stackable: false },
    ])),
    http.post('*/api/pos/orders/99/promotion', async ({ request }) => {
      calls.push({ path: 'promotion', body: await request.json() });
      order = { ...order, total: 90000, discountAmount: 10000 };
      return HttpResponse.json(order);
    }),
    http.delete('*/api/pos/orders/99/promotion', () => {
      calls.push({ path: 'remove', body: null });
      return HttpResponse.json(order);
    }),
    http.post('*/api/pos/orders/99/points', async ({ request }) => {
      calls.push({ path: 'points', body: await request.json() });
      used = 40;
      order = { ...order, total: 91000, discountAmount: 9000 };
      return HttpResponse.json(order);
    }),
    http.post('*/api/pos/orders/99/benefits', async ({ request }) => {
      const body = await request.json() as { points?: number; promotionId?: number; promotionCode?: string; voucherCode?: string };
      calls.push({ path: 'benefits', body });
      if (body.voucherCode) return HttpResponse.json({ code: 'REWARD_INVALID', message: 'Phiếu quà đã hết hạn' }, { status: 409 });
      if (body.points) { used = body.points; order = { ...order, total: 91000, discountAmount: 9000 }; }
      return HttpResponse.json(order);
    }),
    http.post('*/api/pos/orders/99/voucher', async ({ request }) => {
      calls.push({ path: 'voucher', body: await request.json() });
      return HttpResponse.json({ code: 'REWARD_INVALID', message: 'Phiếu quà đã hết hạn' }, { status: 409 });
    }),
  );
  useSession.getState().start({
    accessToken: 'test', expiresAt: '2099-01-01T00:00:00Z',
    employee: { id: 1, code: 'TN', fullName: 'Thu ngân', position: 'Thu ngân', permissions: ['ORDER_CREATE', 'ORDER_PAYMENT', 'ORDER_DISCOUNT'] },
  });
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter initialEntries={['/pos/pay/99']}><Routes><Route path="/pos/pay/:id" element={<PosPayPage />} /></Routes></MemoryRouter>
  </QueryClientProvider>);
  return calls;
}

afterEach(() => useSession.getState().logout());

it('chọn nhanh tiền khách đưa và xem hóa đơn tạm tính', async () => {
  setup();
  server.use(http.get('*/api/pos/orders/99/invoice', () => HttpResponse.json({
    remainingAmount: 55000, netPaidTotal: 0, pointsUsed: 0, pointsDiscount: 0, discounts: [],
  })));
  const user = userEvent.setup();
  expect(screen.queryByLabelText('Tiền khách đưa')).toBeNull();
  await user.click(await screen.findByRole('button', { name: 'Tiếp tục thanh toán' }));
  await user.click(await screen.findByRole('button', { name: /Vừa đủ · 55\.000\s*₫/ }));
  expect((screen.getByLabelText('Tiền khách đưa') as HTMLInputElement).value).toBe('55000');
  expect(screen.getByRole('button', { name: /60\.000\s*₫/ })).toBeTruthy();
  expect(screen.getByRole('button', { name: /200\.000\s*₫/ })).toBeTruthy();
  await user.click(screen.getByRole('button', { name: /500\.000\s*₫/ }));
  expect((screen.getByLabelText('Tiền khách đưa') as HTMLInputElement).value).toBe('500000');
  await user.click(screen.getByRole('button', { name: 'Xem & In hóa đơn (80mm)' }));
  const receipt = screen.getByRole('dialog', { name: 'Hóa đơn A099' });
  expect(within(receipt).getByText('PHIẾU TẠM TÍNH')).toBeTruthy();
  expect(within(receipt).getByText('TỔNG CỘNG')).toBeTruthy();
});

it('chỉ có một nút khách hàng và không hiện giảm giá tay', async () => {
  setup();
  expect(await screen.findAllByRole('button', { name: 'Khách hàng & ưu đãi' })).toHaveLength(1);
  expect(screen.queryByRole('button', { name: 'Giảm giá tay' })).toBeNull();
});

it('không hiện giảm giá nếu thiếu quyền trực tiếp', async () => {
  setup();
  const session = useSession.getState().session!;
  useSession.getState().start({ ...session, employee: { ...session.employee, permissions: ['ORDER_CREATE', 'ORDER_PAYMENT'] } });
  expect(await screen.findByText('Thu tiền đơn A099')).toBeTruthy();
  expect(screen.queryByRole('button', { name: 'Giảm giá tay' })).toBeNull();
});

it('tìm SĐT, gắn khách, hiển thị ưu đãi hạng và xác nhận đổi điểm một lần', async () => {
  const calls = setup();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.type(screen.getByLabelText('Số điện thoại khách'), customer.phone);
  await user.click(screen.getByRole('button', { name: 'Tìm khách' }));
  await user.click(await screen.findByRole('button', { name: /Gắn Khách thử/ }));
  // Đợi danh sách kết quả tìm kiếm đóng, nếu không nút "Gắn …" cũng khớp chữ hạng/điểm.
  await waitFor(() => expect(screen.queryByRole('button', { name: /Gắn Khách thử/ })).toBeNull());
  expect(await screen.findByText(/Vàng · 240 điểm/)).toBeTruthy();
  expect(await screen.findByText(/Ưu đãi hạng/)).toBeTruthy();
  await user.click(screen.getByRole('button', { name: 'Ưu đãi & điểm' }));
  await user.type(screen.getByLabelText('Số điểm đổi (không bắt buộc)'), '40');
  await user.click(screen.getByRole('button', { name: 'Xác nhận ưu đãi' }));
  expect(calls.filter(c => c.path === 'benefits')).toHaveLength(0);
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Áp dụng ưu đãi' }));
  await waitFor(() => expect(calls).toContainEqual({ path: 'benefits', body: { points: 40 } }));
  await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Khách hàng & ưu đãi' })).toBeNull());
  expect(await screen.findByText('Đã đổi 40 điểm')).toBeTruthy();
  await user.click(screen.getByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.click(screen.getByRole('button', { name: 'Ưu đãi & điểm' }));
  expect((screen.getByLabelText('Số điểm đổi (không bắt buộc)') as HTMLInputElement).disabled).toBe(true);
  expect(calls).toContainEqual({ path: 'attach', body: { customerId: 7 } });
  expect(calls).toContainEqual({ path: 'search', body: customer.phone });
});

it('xác nhận khi không chọn ưu đãi sẽ đóng popup mà không gọi API ghi', async () => {
  const calls = setup();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.click(screen.getByRole('button', { name: 'Ưu đãi & điểm' }));
  await user.click(await screen.findByRole('button', { name: 'Xác nhận ưu đãi' }));
  await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Khách hàng & ưu đãi' })).toBeNull());
  expect(calls.filter(call => call.path === 'benefits')).toHaveLength(0);
});

it('gửi mã khuyến mãi và điểm cùng một yêu cầu sau xác nhận', async () => {
  const calls = setup();
  server.use(http.post('*/api/pos/orders/99/benefits', async ({ request }) => {
    calls.push({ path: 'combined', body: await request.json() });
    return HttpResponse.json(baseOrder);
  }));
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.type(screen.getByLabelText('Số điện thoại khách'), customer.phone);
  await user.click(screen.getByRole('button', { name: 'Tìm khách' }));
  await user.click(await screen.findByRole('button', { name: /Gắn Khách thử/ }));
  await user.click(screen.getByRole('button', { name: 'Ưu đãi & điểm' }));
  await user.type(screen.getByLabelText('Mã khuyến mãi (không bắt buộc)'), 'VANG');
  await user.type(screen.getByLabelText('Số điểm đổi (không bắt buộc)'), '40');
  expect(screen.queryByLabelText('Mã phiếu quà')).toBeNull();
  await user.click(screen.getByRole('button', { name: 'Xác nhận ưu đãi' }));
  expect(calls.filter(call => call.path === 'combined')).toHaveLength(0);
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Áp dụng ưu đãi' }));
  await waitFor(() => expect(calls).toContainEqual({
    path: 'combined',
    body: { promotionCode: 'VANG', points: 40 },
  }));
});

it('xác minh mã tại quầy và hướng dẫn khách tự đặt mật khẩu', async () => {
  setup();
  const calls: unknown[] = [];
  server.use(
    http.post('*/api/pos/customers', () => HttpResponse.json({ ...customer, email: 'khach@example.com', activationEmailSent: true }, { status: 201 })),
    http.post('*/api/pos/customers/7/activation/verify', async ({ request }) => {
      calls.push(await request.json());
      return HttpResponse.json({ sent: true, expiresInSeconds: 600 });
    }),
  );
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.click(screen.getByRole('button', { name: 'Tạo khách' }));
  await user.type(screen.getByLabelText('Tên khách mới'), customer.fullName);
  await user.type(screen.getByLabelText('Số điện thoại khách mới'), customer.phone);
  await user.type(screen.getByLabelText('Email khách mới (không bắt buộc)'), 'khach@example.com');
  await user.click(screen.getByRole('button', { name: 'Xác nhận tạo khách' }));
  await user.type(await screen.findByLabelText('Mã xác minh email'), '123456');
  await user.click(screen.getByRole('button', { name: 'Xác minh mã' }));
  await waitFor(() => expect(calls).toEqual([{ code: '123456' }]));
  expect(await screen.findByText(/tài khoản chưa kích hoạt/)).toBeTruthy();
  expect(await screen.findByRole('button', { name: 'Gỡ khách' })).toBeTruthy();
  expect(screen.queryByRole('button', { name: 'Tìm khách' })).toBeNull();
  expect(screen.queryByRole('button', { name: 'Tạo khách' })).toBeNull();
});

it('tạo khách và áp mã khuyến mãi', async () => {
  const calls = setup();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  expect(screen.queryByLabelText('Tên khách mới')).toBeNull();
  await user.type(screen.getByLabelText('Số điện thoại khách'), '0999999999');
  await user.click(screen.getByRole('button', { name: 'Tạo khách' }));
  expect(screen.queryByLabelText('Số điện thoại khách')).toBeNull();
  expect(screen.queryByRole('button', { name: 'Tìm khách' })).toBeNull();
  expect((screen.getByLabelText('Số điện thoại khách mới') as HTMLInputElement).value).toBe('');
  await user.type(screen.getByLabelText('Tên khách mới'), customer.fullName);
  await user.type(screen.getByLabelText('Số điện thoại khách mới'), customer.phone);
  await user.click(screen.getByRole('button', { name: 'Xác nhận tạo khách' }));
  await waitFor(() => expect(calls).toContainEqual({ path: 'create', body: { fullName: customer.fullName, phone: customer.phone } }));
  await waitFor(() => expect(calls).toContainEqual({ path: 'attach', body: { customerId: customer.id } }));
  await user.click(screen.getByRole('button', { name: 'Ưu đãi & điểm' }));
  await user.type(screen.getByLabelText('Mã khuyến mãi (không bắt buộc)'), 'VANG');
  await user.click(screen.getByRole('button', { name: 'Xác nhận ưu đãi' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Áp dụng ưu đãi' }));
  await waitFor(() => expect(calls).toContainEqual({ path: 'benefits', body: { promotionCode: 'VANG' } }));
});

it('giữ khách đã tạo để chọn lại nếu gắn đơn thất bại', async () => {
  setup();
  server.use(http.put('*/api/pos/orders/99/customer', () =>
    HttpResponse.json({ code: 'ORDER_LOCKED', message: 'Đơn không thể sửa' }, { status: 409 })));
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.click(screen.getByRole('button', { name: 'Tạo khách' }));
  await user.type(screen.getByLabelText('Tên khách mới'), customer.fullName);
  await user.type(screen.getByLabelText('Số điện thoại khách mới'), customer.phone);
  await user.click(screen.getByRole('button', { name: 'Xác nhận tạo khách' }));
  expect(await screen.findByText(/Đã tạo khách nhưng chưa gắn được vào đơn/)).toBeTruthy();
  expect(await screen.findByRole('button', { name: /Gắn Khách thử/ })).toBeTruthy();
});

it('không đổi điểm không dương, hiển thị lỗi không đủ điểm và không cập nhật tổng tiền giả', async () => {
  setup();
  server.use(http.post('*/api/pos/orders/99/benefits', () =>
    HttpResponse.json({ code: 'POINTS_INSUFFICIENT', message: 'Khách không đủ điểm' }, { status: 409 })));
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.type(screen.getByLabelText('Số điện thoại khách'), customer.phone);
  await user.click(screen.getByRole('button', { name: 'Tìm khách' }));
  await user.click(await screen.findByRole('button', { name: /Gắn Khách thử/ }));
  await user.click(screen.getByRole('button', { name: 'Ưu đãi & điểm' }));
  await user.type(screen.getByLabelText('Số điểm đổi (không bắt buộc)'), '0');
  expect((screen.getByRole('button', { name: 'Xác nhận ưu đãi' }) as HTMLButtonElement).disabled).toBe(true);
  await user.clear(screen.getByLabelText('Số điểm đổi (không bắt buộc)'));
  await user.type(screen.getByLabelText('Số điểm đổi (không bắt buộc)'), '241');
  expect(screen.getByText('Số điểm đổi vượt số điểm hiện có.')).toBeTruthy();
  expect((screen.getByRole('button', { name: 'Xác nhận ưu đãi' }) as HTMLButtonElement).disabled).toBe(true);
  await user.clear(screen.getByLabelText('Số điểm đổi (không bắt buộc)'));
  await user.type(screen.getByLabelText('Số điểm đổi (không bắt buộc)'), '200');
  await user.click(screen.getByRole('button', { name: 'Xác nhận ưu đãi' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Áp dụng ưu đãi' }));
  expect((await screen.findByText('Khách không đủ điểm')).getAttribute('role')).toBe('alert');
  expect(screen.getByRole('dialog', { name: 'Khách hàng & ưu đãi' })).toBeTruthy();
  expect(screen.queryByText(/Đã đổi \d+ điểm/)).toBeNull();
});

it('gỡ khách cần xác nhận', async () => {
  const calls = setup();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.type(screen.getByLabelText('Số điện thoại khách'), customer.phone);
  await user.click(screen.getByRole('button', { name: 'Tìm khách' }));
  await user.click(await screen.findByRole('button', { name: /Gắn Khách thử/ }));
  await user.click(await screen.findByRole('button', { name: 'Gỡ khách' }));
  expect(calls.some(c => c.path === 'attach' && (c.body as { customerId: number | null }).customerId === null)).toBe(false);
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Gỡ khách' }));
  await waitFor(() => expect(calls).toContainEqual({ path: 'attach', body: { customerId: null } }));
});

it('hiển thị danh sách khách trống và lỗi khi tải lại', async () => {
  setup();
  server.use(
    http.get('*/api/pos/customers', () => HttpResponse.json([])),
    http.get('*/api/pos/orders/99/promotions/available', () => HttpResponse.json([])),
  );
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.type(screen.getByLabelText('Số điện thoại khách'), '0900000000');
  await user.click(screen.getByRole('button', { name: 'Tìm khách' }));
  expect(await screen.findByText('Không tìm thấy khách. Có thể tạo khách mới.')).toBeTruthy();
  server.use(http.get('*/api/pos/customers', () =>
    HttpResponse.json({ code: 'INTERNAL_ERROR', message: 'Không tải được khách' }, { status: 500 })));
  await user.clear(screen.getByLabelText('Số điện thoại khách'));
  await user.type(screen.getByLabelText('Số điện thoại khách'), '0900000001');
  await user.click(screen.getByRole('button', { name: 'Tìm khách' }));
  expect(await screen.findByText('Không tải được khách')).toBeTruthy();
});
