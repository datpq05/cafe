import { afterEach, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { AdminLayout } from './StaffLayouts';
import { useSession } from '../stores/session';

const adminSession = {
  accessToken: 'admin-tok',
  expiresAt: '2099-01-01T00:00:00Z',
  employee: {
    id: 1,
    code: 'AD1',
    fullName: 'Quản lý',
    position: 'Manager',
    permissions: ['SHIFT_MANAGE', 'REPORT_VIEW', 'CASH_APPROVE'],
  },
};

function renderAdmin(initialPath: string, permissions = adminSession.employee.permissions) {
  useSession.getState().start({
    ...adminSession,
    employee: { ...adminSession.employee, permissions },
  });
  return render(
    <MemoryRouter initialEntries={[initialPath]}>
      <Routes>
        <Route element={<AdminLayout />}>
          <Route path="/admin/reports" element={<div>Báo cáo doanh thu</div>} />
          <Route path="/admin/reports/sales" element={<div>Báo cáo doanh thu</div>} />
          <Route path="/admin/reports/profit" element={<div>Báo cáo lãi lỗ</div>} />
          <Route path="/admin/reports/products" element={<div>Hiệu quả món</div>} />
          <Route path="/admin/cash-shifts" element={<div>Ca két</div>} />
        </Route>
      </Routes>
    </MemoryRouter>,
  );
}

afterEach(() => {
  window.localStorage.clear();
  useSession.getState().logout();
});

it('chỉ đánh dấu mục Doanh thu khi ở /admin/reports hoặc /admin/reports/sales và bỏ đánh dấu khi sang mục khác', async () => {
  const user = userEvent.setup();
  renderAdmin('/admin/reports');

  const salesLink = screen.getByRole('link', { name: 'Doanh thu' });
  const cashShiftLink = screen.getByRole('link', { name: 'Ca két' });

  expect(salesLink.getAttribute('aria-current')).toBe('page');
  expect(cashShiftLink.getAttribute('aria-current')).toBeNull();

  await user.click(cashShiftLink);
  expect(cashShiftLink.getAttribute('aria-current')).toBe('page');
  expect(salesLink.getAttribute('aria-current')).toBeNull();

  await user.click(salesLink);
  expect(salesLink.getAttribute('aria-current')).toBe('page');
  expect(cashShiftLink.getAttribute('aria-current')).toBeNull();
});

it.each([
  ['chủ quán', ['PRODUCT_MANAGE', 'STOCK_MANAGE', 'REPORT_VIEW', 'SHIFT_MANAGE', 'PAYROLL_VIEW']],
  ['quản lý', ['PRODUCT_MANAGE', 'STOCK_MANAGE', 'SHIFT_MANAGE']],
  ['nhân viên', ['ORDER_CREATE']],
])('không hiển thị các mục đã bỏ cho %s', (_role, permissions) => {
  renderAdmin('/admin/reports', permissions);

  for (const name of ['Công thức', 'Xuất hủy', 'Kiểm kho', 'Hiệu quả món', 'Lãi lỗ', 'Thu chi', 'Hóa đơn điện tử', 'Nhật ký', 'Chấm công', 'Bảng lương']) {
    expect(screen.queryByRole('link', { name: new RegExp(`^${name}$`) })).toBeNull();
  }
});

it('sidebar cuộn độc lập và hỗ trợ thu gọn, mở rộng từng nhóm menu', async () => {
  const user = userEvent.setup();
  renderAdmin('/admin/reports/sales');

  const nav = screen.getByRole('navigation', { name: 'Quản trị' });
  expect(nav.className).toContain('overflow-y-auto');
  expect(nav.className).toContain('nav-scroll');

  const financeToggle = screen.getByRole('button', { name: 'Tài chính' });
  expect(financeToggle.getAttribute('aria-expanded')).toBe('true');
  expect(screen.getByRole('link', { name: 'Doanh thu' })).toBeTruthy();

  await user.click(financeToggle);
  expect(financeToggle.getAttribute('aria-expanded')).toBe('false');
  expect(screen.queryByRole('link', { name: 'Doanh thu' })).toBeNull();

  await user.click(financeToggle);
  expect(financeToggle.getAttribute('aria-expanded')).toBe('true');
  expect(screen.getByRole('link', { name: 'Doanh thu' })).toBeTruthy();
});
