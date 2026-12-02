import { afterEach, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { AppRoutes } from '../../app/router';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';

function renderAdmin(path: string, permissions: string[]) {
  useSession.getState().start({
    accessToken: 'admin-tok',
    expiresAt: '2099-01-01T00:00:00Z',
    employee: { id: 1, code: 'AD1', fullName: 'Quản trị', position: 'Chủ quán', permissions },
  });
  return render(
    <Providers>
      <MemoryRouter initialEntries={[path]}>
        <AppRoutes />
      </MemoryRouter>
    </Providers>,
  );
}

afterEach(() => {
  useSession.getState().logout();
});

it('quản lý mở tổng quan thấy số trong ngày và ẩn menu lương, lãi lỗ', async () => {
  server.use(
    http.get('*/api/admin/dashboard', () =>
      HttpResponse.json({
        businessDate: '2026-12-02',
        revenue: 1200000,
        orderCount: 15,
        dineInOrders: 10,
        takeawayOrders: 5,
        averageOrderValue: 80000,
        hourlyOrders: [{ hour: 8, orders: 5 }],
        topProducts: [{ productId: 1, productName: 'Latte', quantity: 8, grossSales: 440000 }],
        pendingTasks: { leaveRequests: 2, swapRequests: 1, unapprovedCashShifts: 1, lowOrNegativeStock: 3, expiringStock: 0 },
      }),
    ),
  );

  renderAdmin('/admin', ['SHIFT_MANAGE', 'ORDER_CREATE', 'STOCK_MANAGE']);
  expect(await screen.findByText(/1\.200\.000/)).toBeTruthy();
  expect(screen.getByRole('link', { name: /Đơn nghỉ phép chờ duyệt/ })).toBeTruthy();
  expect(screen.queryByRole('link', { name: 'Bảng lương' })).toBeNull();
  expect(screen.queryByRole('link', { name: 'Lãi lỗ' })).toBeNull();
});

it('kiểm kho mù không lộ tồn hệ thống trước khi đếm, và sửa món STALE_DATA giữ nội dung đang nhập', async () => {
  server.use(
    http.get('*/api/admin/ingredients', () =>
      HttpResponse.json([
        { id: 1, code: 'CF', name: 'Cà phê hạt', kind: 'RAW', unit: 'g', onHand: 12345, stockValue: 500000, lastUnitCost: 40, minStock: 1000, stockState: 'OK' },
      ]),
    ),
    http.get('*/api/admin/stock-documents', () => HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })),
    http.get('*/api/admin/products/1', () =>
      HttpResponse.json({
        id: 1, sku: 'A1', name: 'Artisan Latte', categoryId: 1, categoryName: 'Cà phê', status: 'ACTIVE', badge: null, version: 1,
        variants: [{ id: 10, name: 'M', price: 55000, active: true }],
      }),
    ),
    http.get('*/api/admin/categories', () => HttpResponse.json([{ id: 1, name: 'Cà phê', displayOrder: 1, active: true }])),
    http.put('*/api/admin/products/1', () => HttpResponse.json({ code: 'STALE_DATA', message: 'Dữ liệu cũ' }, { status: 409 })),
  );

  renderAdmin('/admin/stocktakes', ['STOCK_MANAGE']);
  await screen.findByRole('heading', { name: /Kiểm kho/ });
  expect(screen.queryByText(/12345/)).toBeNull();

  renderAdmin('/admin/products/1', ['PRODUCT_MANAGE']);
  const nameInput = await screen.findByLabelText('Tên món');
  const user = userEvent.setup();
  await user.clear(nameInput);
  await user.type(nameInput, 'Latte Mới');
  await user.click(screen.getByRole('button', { name: 'Lưu món' }));
  expect(await screen.findByText(/Dữ liệu món vừa bị người khác sửa/)).toBeTruthy();
  expect(screen.getByDisplayValue('Latte Mới')).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Tải bản mới' })).toBeTruthy();
});

it('xếp ca hiện lỗi tại ô khi trùng ca và hóa đơn điện tử luôn có nhãn Mô phỏng', async () => {
  server.use(
    http.get('*/api/admin/employees', () =>
      HttpResponse.json([{ id: 3, code: 'NV3', fullName: 'Phục vụ C', phone: null, position: 'Phục vụ', employmentType: 'PART_TIME', status: 'ACTIVE', roles: ['SERVER'] }]),
    ),
    http.get('*/api/admin/shift-templates', () =>
      HttpResponse.json([{ id: 1, code: 'S', name: 'Sáng', startTime: '07:00', endTime: '12:00' }]),
    ),
    http.get('*/api/admin/schedule', () => HttpResponse.json({
      weekStart: '2026-11-30',
      weekEnd: '2026-12-06',
      assignments: [],
      understaffedWarnings: [],
    })),
    http.put('*/api/admin/schedule/cells', () => HttpResponse.json({ code: 'SHIFT_OVERLAP', message: 'Chồng ca đã xếp' }, { status: 409 })),
    http.get('*/api/admin/einvoices', () =>
      HttpResponse.json({
        items: [{
          simulated: true, label: 'Mô phỏng', id: 5, orderId: 99, adjustsId: null, status: 'ISSUED',
          invoiceNumber: 'MP00000005', taxAuthorityCode: 'MP-CQT-00000005', buyerName: 'Khách', buyerTaxCode: '0101234567',
          buyerEmail: null, amount: 55000, errorMessage: null, issuedAt: '2026-12-02T01:00:00Z', createdAt: '2026-12-02T01:00:00Z',
        }],
        page: 0, size: 50, total: 1,
      }),
    ),
  );

  renderAdmin('/admin/shifts', ['SHIFT_MANAGE', 'USER_MANAGE']);
  const cellSelect = await screen.findByLabelText('Ca NV3 2026-11-30');
  await userEvent.selectOptions(cellSelect, '1');
  expect(await screen.findByText('Chồng ca đã xếp')).toBeTruthy();

  renderAdmin('/admin/einvoices', ['REPORT_VIEW']);
  await screen.findByText(/MP00000005/);
  const badges = screen.getAllByText('Mô phỏng');
  expect(badges.length).toBeGreaterThanOrEqual(2);
});
