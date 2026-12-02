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

function renderAdmin(initialPath: string) {
  useSession.getState().start(adminSession);
  return render(
    <MemoryRouter initialEntries={[initialPath]}>
      <Routes>
        <Route element={<AdminLayout />}>
          <Route path="/admin/reports" element={<div>Báo cáo doanh thu</div>} />
          <Route path="/admin/reports/sales" element={<div>Báo cáo doanh thu</div>} />
          <Route path="/admin/reports/profit" element={<div>Báo cáo lãi lỗ</div>} />
          <Route path="/admin/reports/products" element={<div>Hiệu quả món</div>} />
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
  const profitLink = screen.getByRole('link', { name: 'Lãi lỗ' });
  const productsLink = screen.getByRole('link', { name: 'Hiệu quả món' });

  expect(salesLink.getAttribute('aria-current')).toBe('page');
  expect(profitLink.getAttribute('aria-current')).toBeNull();
  expect(productsLink.getAttribute('aria-current')).toBeNull();

  await user.click(profitLink);
  expect(profitLink.getAttribute('aria-current')).toBe('page');
  expect(salesLink.getAttribute('aria-current')).toBeNull();
  expect(productsLink.getAttribute('aria-current')).toBeNull();

  await user.click(productsLink);
  expect(productsLink.getAttribute('aria-current')).toBe('page');
  expect(salesLink.getAttribute('aria-current')).toBeNull();
  expect(profitLink.getAttribute('aria-current')).toBeNull();

  await user.click(salesLink);
  expect(salesLink.getAttribute('aria-current')).toBe('page');
  expect(profitLink.getAttribute('aria-current')).toBeNull();
  expect(productsLink.getAttribute('aria-current')).toBeNull();
});

it('sidebar cuộn độc lập và hỗ trợ thu gọn, mở rộng từng nhóm menu', async () => {
  const user = userEvent.setup();
  renderAdmin('/admin/reports/sales');

  const nav = screen.getByRole('navigation', { name: 'Quản trị' });
  expect(nav.className).toContain('overflow-y-auto');
  expect(nav.className).toContain('nav-scroll');

  const financeToggle = screen.getByRole('button', { name: 'Tài chính' });
  expect(financeToggle.getAttribute('aria-expanded')).toBe('true');
  expect(screen.getByRole('link', { name: 'Lãi lỗ' })).toBeTruthy();

  await user.click(financeToggle);
  expect(financeToggle.getAttribute('aria-expanded')).toBe('false');
  expect(screen.queryByRole('link', { name: 'Lãi lỗ' })).toBeNull();

  await user.click(financeToggle);
  expect(financeToggle.getAttribute('aria-expanded')).toBe('true');
  expect(screen.getByRole('link', { name: 'Lãi lỗ' })).toBeTruthy();
});
