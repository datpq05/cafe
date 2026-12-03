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
  await user.click(screen.getByRole('button', { name: 'Điểm & phiếu' }));
  await user.type(screen.getByLabelText('Số điểm đổi'), '40');
  await user.click(screen.getByRole('button', { name: 'Đổi điểm' }));
  expect(calls.filter(c => c.path === 'points')).toHaveLength(0);
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận đổi điểm' }));
  await waitFor(() => expect(calls).toContainEqual({ path: 'points', body: { points: 40 } }));
  expect(await screen.findByText('Đã đổi 40 điểm')).toBeTruthy();
  expect((screen.getByRole('button', { name: 'Đổi điểm' }) as HTMLButtonElement).disabled).toBe(true);
  expect(calls).toContainEqual({ path: 'attach', body: { customerId: 7 } });
  expect(calls).toContainEqual({ path: 'search', body: customer.phone });
});

it('tạo khách, chọn khuyến mãi, áp mã và hiện lỗi phiếu quà từ server', async () => {
  const calls = setup();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.type(screen.getByLabelText('Tên khách mới'), customer.fullName);
  await user.type(screen.getByLabelText('Số điện thoại khách'), customer.phone);
  expect((screen.getByLabelText('Số điện thoại khách mới') as HTMLInputElement).value).toBe(customer.phone);
  await user.click(screen.getByRole('button', { name: 'Tạo khách' }));
  await waitFor(() => expect(calls).toContainEqual({ path: 'create', body: { fullName: customer.fullName, phone: customer.phone } }));
  await user.click(screen.getByRole('button', { name: 'Khuyến mãi' }));
  await user.click(await screen.findByRole('button', { name: /Chọn Giờ vàng/ }));
  await waitFor(() => expect(calls).toContainEqual({ path: 'promotion', body: { promotionId: 3 } }));
  await user.type(screen.getByLabelText('Mã ưu đãi'), 'VANG');
  await user.click(screen.getByRole('button', { name: 'Áp mã' }));
  await waitFor(() => expect(calls).toContainEqual({ path: 'promotion', body: { code: 'VANG' } }));
  await user.click(screen.getByRole('button', { name: 'Gỡ khuyến mãi' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Gỡ khuyến mãi' }));
  await waitFor(() => expect(calls.some(c => c.path === 'remove')).toBe(true));
  await user.click(screen.getByRole('button', { name: /^Khách hàng$/ }));
  await user.click(screen.getByRole('button', { name: 'Tìm khách' }));
  await user.click(await screen.findByRole('button', { name: /Gắn Khách thử/ }));
  await user.click(screen.getByRole('button', { name: 'Điểm & phiếu' }));
  await user.type(screen.getByLabelText('Mã phiếu quà'), 'bde75a71-a742-4f91-8209-b212d521d47b');
  await user.click(screen.getByRole('button', { name: 'Áp phiếu quà' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Áp phiếu quà' }));
  expect((await screen.findByText('Phiếu quà đã hết hạn')).getAttribute('role')).toBe('alert');
});

it('không đổi điểm không dương, hiển thị lỗi không đủ điểm và không cập nhật tổng tiền giả', async () => {
  setup();
  server.use(http.post('*/api/pos/orders/99/points', () =>
    HttpResponse.json({ code: 'POINTS_INSUFFICIENT', message: 'Khách không đủ điểm' }, { status: 409 })));
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.type(screen.getByLabelText('Số điện thoại khách'), customer.phone);
  await user.click(screen.getByRole('button', { name: 'Tìm khách' }));
  await user.click(await screen.findByRole('button', { name: /Gắn Khách thử/ }));
  await user.click(screen.getByRole('button', { name: 'Điểm & phiếu' }));
  await user.type(screen.getByLabelText('Số điểm đổi'), '0');
  expect((screen.getByRole('button', { name: 'Đổi điểm' }) as HTMLButtonElement).disabled).toBe(true);
  await user.clear(screen.getByLabelText('Số điểm đổi'));
  await user.type(screen.getByLabelText('Số điểm đổi'), '241');
  await user.click(screen.getByRole('button', { name: 'Đổi điểm' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận đổi điểm' }));
  expect((await screen.findByText('Khách không đủ điểm')).getAttribute('role')).toBe('alert');
  expect(screen.queryByText(/Đã đổi \d+ điểm/)).toBeNull();
});

it('phiếu quà thành công gửi đúng UUID, gỡ khách cần xác nhận', async () => {
  const calls = setup();
  const voucherCode = 'bde75a71-a742-4f91-8209-b212d521d47b';
  server.use(http.post('*/api/pos/orders/99/voucher', async ({ request }) => {
    calls.push({ path: 'voucher-ok', body: await request.json() });
    return HttpResponse.json(baseOrder);
  }));
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Khách hàng & ưu đãi' }));
  await user.type(screen.getByLabelText('Số điện thoại khách'), customer.phone);
  await user.click(screen.getByRole('button', { name: 'Tìm khách' }));
  await user.click(await screen.findByRole('button', { name: /Gắn Khách thử/ }));
  await user.click(screen.getByRole('button', { name: 'Điểm & phiếu' }));
  await user.type(screen.getByLabelText('Mã phiếu quà'), voucherCode);
  await user.click(screen.getByRole('button', { name: 'Áp phiếu quà' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Áp phiếu quà' }));
  await waitFor(() => expect(calls).toContainEqual({ path: 'voucher-ok', body: { code: voucherCode } }));
  await waitFor(() => expect(screen.queryByRole('alertdialog')).toBeNull());
  await user.click(screen.getByRole('button', { name: /^Khách hàng$/ }));
  await user.click(screen.getByRole('button', { name: 'Gỡ khách' }));
  expect(calls.some(c => c.path === 'attach' && (c.body as { customerId: number | null }).customerId === null)).toBe(false);
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Gỡ khách' }));
  await waitFor(() => expect(calls).toContainEqual({ path: 'attach', body: { customerId: null } }));
});

it('hiển thị danh sách khách và khuyến mãi trống, lỗi khi tải lại', async () => {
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
  await user.click(screen.getByRole('button', { name: 'Khuyến mãi' }));
  expect(await screen.findByText('Không có khuyến mãi phù hợp.')).toBeTruthy();
  server.use(http.get('*/api/pos/customers', () =>
    HttpResponse.json({ code: 'INTERNAL_ERROR', message: 'Không tải được khách' }, { status: 500 })));
  await user.click(screen.getByRole('button', { name: /^Khách hàng$/ }));
  await user.clear(screen.getByLabelText('Số điện thoại khách'));
  await user.type(screen.getByLabelText('Số điện thoại khách'), '0900000001');
  await user.click(screen.getByRole('button', { name: 'Tìm khách' }));
  expect(await screen.findByText('Không tải được khách')).toBeTruthy();
});
