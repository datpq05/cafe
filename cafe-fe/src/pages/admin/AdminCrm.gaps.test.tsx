import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { MemoryRouter } from 'react-router';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';
import { AdminCustomersPage, AdminPromotionsPage } from './AdminCrmPages';
import { AdminOrdersPage } from './AdminOrdersPage';
import { AdminCashbookPage } from './AdminFinanceSystemPages';
import { AdminSalesReportPage } from './AdminReportsPages';

beforeEach(() => server.use(
  http.get('*/api/admin/rewards', () => HttpResponse.json([])),
  http.get('*/api/admin/tiers', () => HttpResponse.json([])),
));
afterEach(() => { useSession.getState().logout(); vi.restoreAllMocks(); vi.unstubAllGlobals(); });

it('hiển thị báo cáo và tải chi tiết khách hàng theo lựa chọn', async () => {
  useSession.getState().start({
    accessToken: 'token', expiresAt: '2099-01-01T00:00:00Z',
    employee: { id: 1, code: 'AD', fullName: 'Quản trị', position: 'Chủ quán', permissions: ['PRODUCT_MANAGE', 'REPORT_VIEW'] },
  });
  server.use(
    http.get('*/api/admin/customers', () => HttpResponse.json([{ id: 4, fullName: 'Lan', phone: '0900', tierName: 'Bạc', pointsBalance: 20, totalSpent: 50000 }])),
    http.get('*/api/admin/reports/customers', () => HttpResponse.json({ totalCustomers: 7, returningCustomers: 2, totalPointsBalance: 20, rows: [] })),
    http.get('*/api/admin/customers/4', () => HttpResponse.json({
      customer: { id: 4, fullName: 'Lan', phone: '0900', email: null, tierName: 'Bạc', pointsBalance: 20, totalSpent: 50000 },
      pointsHistory: [], recentOrders: [{ id: 2, code: 'DH02', total: 50000, createdAt: '2026-12-02T01:00:00Z' }],
    })),
  );
  render(<Providers><AdminCustomersPage /></Providers>);
  expect(await screen.findByText('Tổng khách hàng')).toBeTruthy();
  await userEvent.click(await screen.findByRole('button', { name: 'Chi tiết' }));
  expect(await screen.findByText(/DH02/)).toBeTruthy();
  expect(screen.getByText('Chưa có lịch sử điểm.')).toBeTruthy();
});

it('hiển thị lỗi khi không tải được chi tiết khách', async () => {
  server.use(
    http.get('*/api/admin/customers', () => HttpResponse.json([{ id: 4, fullName: 'Lan', phone: null, tierName: 'Bạc', pointsBalance: 0, totalSpent: 0 }])),
    http.get('*/api/admin/customers/4', () => HttpResponse.json({ code: 'NOT_FOUND', message: 'Không tìm thấy khách' }, { status: 404 })),
  );
  render(<Providers><AdminCustomersPage /></Providers>);
  await userEvent.click(await screen.findByRole('button', { name: 'Chi tiết' }));
  expect(await screen.findByText('Không tìm thấy khách', {}, { timeout: 10000 })).toBeTruthy();
});

it('sửa khuyến mãi giữ nguyên các điều kiện không được chỉnh', async () => {
  const promotion = {
    id: 3, name: 'Giảm giá', code: 'SAVE', kind: 'FIXED', value: 10000, rule: {}, maxDiscount: null,
    minOrder: 30000, minTierId: null, forDineIn: true, forTakeaway: true, stackable: false,
    startsAt: '2026-12-01T00:00:00+07:00', endsAt: '2026-12-31T00:00:00+07:00',
    weekdays: null, timeFrom: null, timeTo: null, usageLimit: 20, perCustomerLimit: null,
    active: true, productIds: [8], categoryIds: [], usedCount: 1, createdAt: '', updatedAt: '',
  };
  let saved: Record<string, unknown> | undefined;
  server.use(
    http.get('*/api/admin/promotions', () => HttpResponse.json({ items: [promotion], page: 0, size: 20, total: 1 })),
    http.get('*/api/admin/promotions/3', () => HttpResponse.json(promotion)),
    http.put('*/api/admin/promotions/3', async ({ request }) => {
      saved = await request.json() as Record<string, unknown>;
      return HttpResponse.json(promotion);
    }),
  );
  render(<Providers><AdminPromotionsPage /></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Sửa' }));
  const name = await screen.findByLabelText('Tên chương trình');
  await user.clear(name);
  await user.type(name, 'Ưu đãi mới');
  await user.click(screen.getByRole('button', { name: 'Lưu chương trình' }));
  await waitFor(() => expect(saved).toMatchObject({ name: 'Ưu đãi mới', productIds: [8], usageLimit: 20 }));
});

it('tạo khuyến mãi với thời gian Việt Nam và làm mới danh sách', async () => {
  let body: Record<string, unknown> | undefined;
  let loads = 0;
  server.use(
    http.get('*/api/admin/promotions', () => { loads++; return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 }); }),
    http.post('*/api/admin/promotions', async ({ request }) => { body = await request.json() as Record<string, unknown>; return HttpResponse.json({ id: 1 }, { status: 201 }); }),
  );
  render(<Providers><AdminPromotionsPage /></Providers>);
  const user = userEvent.setup();
  await user.click(screen.getByRole('button', { name: 'Tạo chương trình' }));
  const dialog = within(screen.getByRole('dialog'));
  await user.type(dialog.getByLabelText('Tên chương trình'), 'Ưu đãi');
  await user.type(dialog.getByLabelText('Phần trăm giảm'), '15');
  await user.type(dialog.getByLabelText('Bắt đầu (giờ Việt Nam)'), '2026-12-01T10:00');
  await user.type(dialog.getByLabelText('Kết thúc (giờ Việt Nam)'), '2026-12-31T10:00');
  await user.click(dialog.getByRole('button', { name: 'Tạo chương trình' }));
  await waitFor(() => expect(body).toMatchObject({ name: 'Ưu đãi', kind: 'PERCENT', value: 15, startsAt: '2026-12-01T10:00:00+07:00', rule: {} }));
  await waitFor(() => expect(loads).toBeGreaterThan(1));
});

it('tạo khuyến mãi mua X tặng Y với quy tắc đúng', async () => {
  let body: Record<string, unknown> | undefined;
  server.use(
    http.get('*/api/admin/promotions', () => HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })),
    http.post('*/api/admin/promotions', async ({ request }) => { body = await request.json() as Record<string, unknown>; return HttpResponse.json({ id: 1 }); }),
  );
  render(<Providers><AdminPromotionsPage /></Providers>);
  const user = userEvent.setup();
  await user.click(screen.getByRole('button', { name: 'Tạo chương trình' }));
  const dialog = within(screen.getByRole('dialog'));
  await user.type(dialog.getByLabelText('Tên chương trình'), 'Mua hai tặng một');
  await user.selectOptions(dialog.getByLabelText('Kiểu ưu đãi'), 'BUY_X_GET_Y');
  await user.type(dialog.getByLabelText('Số lượng mua'), '2');
  await user.type(dialog.getByLabelText('Số lượng tặng'), '1');
  await user.type(dialog.getByLabelText('Bắt đầu (giờ Việt Nam)'), '2026-12-01T10:00');
  await user.type(dialog.getByLabelText('Kết thúc (giờ Việt Nam)'), '2026-12-31T10:00');
  await user.click(dialog.getByRole('button', { name: 'Tạo chương trình' }));
  await waitFor(() => expect(body).toMatchObject({ kind: 'BUY_X_GET_Y', value: null, rule: { buyQty: 2, getQty: 1 } }));
});

it('tạo, sửa và xác nhận xóa quà; cập nhật hạng gửi đủ danh sách', async () => {
  let rewards = [{ id: 1, name: 'Trà', kind: 'FREE_DRINK', pointsCost: 100, value: null, validDays: 30, active: true }];
  let tierBody: unknown;
  let deleted = false;
  server.use(
    http.get('*/api/admin/customers', () => HttpResponse.json([])),
    http.get('*/api/admin/rewards', () => HttpResponse.json(rewards)),
    http.post('*/api/admin/rewards', async ({ request }) => {
      const data = await request.json() as typeof rewards[number];
      rewards = [...rewards, { ...data, id: 2 }];
      return HttpResponse.json(rewards[1], { status: 201 });
    }),
    http.put('*/api/admin/rewards/2', async ({ request }) => {
      const data = await request.json() as typeof rewards[number];
      rewards = rewards.map((r) => r.id === 2 ? { ...data, id: 2 } : r);
      return HttpResponse.json(rewards[1]);
    }),
    http.delete('*/api/admin/rewards/2', () => { deleted = true; rewards = rewards.filter((r) => r.id !== 2); return new HttpResponse(null, { status: 204 }); }),
    http.get('*/api/admin/tiers', () => HttpResponse.json([{ id: 1, code: 'SILVER', name: 'Bạc', minSpent: 100000, discountPercent: 2 }, { id: 2, code: 'GOLD', name: 'Vàng', minSpent: 500000, discountPercent: 5 }])),
    http.put('*/api/admin/tiers', async ({ request }) => { tierBody = await request.json(); return HttpResponse.json([]); }),
  );
  render(<Providers><AdminCustomersPage /></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Thêm quà' }));
  let dialog = within(screen.getByRole('dialog'));
  await user.type(dialog.getByLabelText('Tên quà'), 'Phiếu mới');
  await user.type(dialog.getByLabelText('Giá trị (đồng)'), '50000');
  await user.click(dialog.getByRole('button', { name: 'Lưu quà' }));
  await user.click(await screen.findByRole('button', { name: 'Sửa quà Phiếu mới' }));
  dialog = within(screen.getByRole('dialog'));
  await user.clear(dialog.getByLabelText('Tên quà'));
  await user.type(dialog.getByLabelText('Tên quà'), 'Phiếu sửa');
  await user.click(dialog.getByRole('button', { name: 'Lưu quà' }));
  await user.click(await screen.findByRole('button', { name: 'Xóa quà Phiếu sửa' }));
  expect(deleted).toBe(false);
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận xóa' }));
  await waitFor(() => expect(deleted).toBe(true));
  const input = await screen.findByLabelText('Giảm giá SILVER (%)');
  await user.clear(input);
  await user.type(input, '3');
  await user.click(screen.getByRole('button', { name: 'Lưu hạng thành viên' }));
  await waitFor(() => expect(tierBody).toEqual({ tiers: [{ code: 'SILVER', name: 'Bạc', minSpent: 100000, discountPercent: 3 }, { code: 'GOLD', name: 'Vàng', minSpent: 500000, discountPercent: 5 }] }));
});

it('hiển thị lỗi khi tạo quà bị máy chủ từ chối', async () => {
  server.use(
    http.get('*/api/admin/customers', () => HttpResponse.json([])),
    http.post('*/api/admin/rewards', () => HttpResponse.json({ code: 'INVALID_INPUT', message: 'Quà không hợp lệ' }, { status: 400 })),
  );
  render(<Providers><AdminCustomersPage /></Providers>);
  const user = userEvent.setup();
  await user.click(screen.getByRole('button', { name: 'Thêm quà' }));
  const dialog = within(screen.getByRole('dialog'));
  await user.type(dialog.getByLabelText('Tên quà'), 'Quà');
  await user.type(dialog.getByLabelText('Giá trị (đồng)'), '1000');
  await user.click(dialog.getByRole('button', { name: 'Lưu quà' }));
  expect((await dialog.findByRole('alert')).textContent).toContain('Quà không hợp lệ');
});

it('gửi yêu cầu hóa đơn mô phỏng cho đơn đã thanh toán', async () => {
  useSession.getState().start({ accessToken: 'token', expiresAt: '2099-01-01T00:00:00Z', employee: { id: 1, code: 'AD', fullName: 'Chủ', position: 'Chủ quán', permissions: ['REPORT_VIEW'] } });
  let body: unknown;
  server.use(
    http.get('*/api/admin/orders', () => HttpResponse.json({ items: [{
      id: 99, code: 'DH99', createdAt: '2026-12-02T01:00:00Z', channel: 'DINE_IN', source: 'POS',
      status: 'COMPLETED', paymentStatus: 'PAID', subtotal: 50000, discountAmount: 0, pointsDiscount: 0,
      total: 50000, refunded: 0, netRevenue: 50000, cashierName: null,
    }], page: 0, size: 20, total: 1 })),
    http.post('*/api/admin/orders/99/einvoice', async ({ request }) => { body = await request.json(); return HttpResponse.json({ id: 9 }, { status: 201 }); }),
  );
  render(<Providers><MemoryRouter><AdminOrdersPage /></MemoryRouter></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Xuất HĐĐT' }));
  await user.type(screen.getByLabelText('Tên người mua'), 'Lan');
  await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu' }));
  await waitFor(() => expect(body).toEqual({ buyerName: 'Lan' }));
  expect(await screen.findByText('Đã gửi yêu cầu xuất hóa đơn điện tử mô phỏng.')).toBeTruthy();
});

it('hiển thị giao dịch cần rà soát từ máy chủ', async () => {
  server.use(
    http.get('*/api/admin/payments/review', () => HttpResponse.json({ items: [{ id: 1, provider: 'VNPAY', txnRef: 'GD123', signatureValid: false, responseCode: '99', createdAt: '2026-12-02T01:00:00Z' }], page: 0, size: 20, total: 1 })),
    http.get('*/api/admin/funds', () => HttpResponse.json([])),
    http.get('*/api/admin/cash-transactions', () => HttpResponse.json({ items: [], page: 0, size: 50, total: 0 })),
  );
  render(<Providers><AdminCashbookPage /></Providers>);
  const section = screen.getByRole('region', { name: 'Thanh toán cần rà soát' });
  expect(await within(section).findByText('GD123')).toBeTruthy();
  expect(within(section).getByText('Không')).toBeTruthy();
});

it('xuất Excel doanh thu theo bộ lọc đang chọn', async () => {
  let params: URLSearchParams | undefined;
  const create = vi.fn(() => 'blob:report');
  const revoke = vi.fn();
  vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: create, revokeObjectURL: revoke }));
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
  server.use(
    http.get('*/api/admin/reports/sales', () => HttpResponse.json({ rows: [] })),
    http.get('*/api/admin/reports/sales/excel', ({ request }) => {
      params = new URL(request.url).searchParams;
      return new HttpResponse(new Uint8Array([1, 2, 3]), { headers: { 'Content-Type': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' } });
    }),
  );
  render(<Providers><MemoryRouter initialEntries={['/?from=2026-12-01&to=2026-12-02&groupBy=MONTH']}><AdminSalesReportPage /></MemoryRouter></Providers>);
  await userEvent.click(screen.getByRole('button', { name: 'Xuất Excel' }));
  await waitFor(() => expect(revoke).toHaveBeenCalledWith('blob:report'));
  expect(params?.get('from')).toBe('2026-12-01');
  expect(params?.get('groupBy')).toBe('MONTH');
  expect(create).toHaveBeenCalledOnce();
});

it('báo lỗi khi xuất Excel thất bại', async () => {
  server.use(
    http.get('*/api/admin/reports/sales', () => HttpResponse.json({ rows: [] })),
    http.get('*/api/admin/reports/sales/excel', () => new HttpResponse(null, { status: 403 })),
  );
  render(<Providers><MemoryRouter><AdminSalesReportPage /></MemoryRouter></Providers>);
  await userEvent.click(screen.getByRole('button', { name: 'Xuất Excel' }));
  expect((await screen.findByRole('alert')).textContent).toContain('không có quyền');
});
