import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { useCustomerSession } from '../../stores/customerSession';
import { LoyaltyPage } from './LoyaltyPage';
import { ProfilePage } from './ProfilePage';
import { NotificationsPage } from './NotificationsPage';
import { OrderTrackingPage } from './OrderTrackingPage';
import { OrderHistoryPage } from './OrderHistoryPage';

const profile = { id: 1, fullName: 'An', phone: '0900000000', email: null, avatarUrl: 'avatar', birthday: '2000-01-01', address: null, companyName: null, taxCode: null, invoiceEmail: null, unreadNotificationCount: 2, pointsBalance: 20, totalSpent: 1000000, tierName: 'Bạc', hasPassword: true };
function login() {
  useCustomerSession.getState().login({ accessToken: 'token', expiresAt: '2099-01-01T00:00:00Z', customer: profile as never });
}
function renderPage(path: string, route: string, element: React.ReactNode) {
  return render(<Providers><MemoryRouter initialEntries={[path]}><Routes><Route path={route} element={element} /></Routes></MemoryRouter></Providers>);
}
afterEach(() => useCustomerSession.getState().logout());

it('hiển thị tiến độ hạng theo chi tiêu và số điểm thiếu để đổi quà', async () => {
  login();
  server.use(
    http.get('*/api/customer/loyalty', () => HttpResponse.json({ pointsBalance: 20, currentTier: { name: 'Bạc' }, nextTier: { name: 'Vàng' }, amountToNextTier: 1000000, tierProgressPercent: 50, pointsToCheapestReward: 30 })),
    http.get('*/api/customer/rewards', () => HttpResponse.json([])),
    http.get('*/api/customer/vouchers', () => HttpResponse.json([])),
    http.get('*/api/customer/loyalty/history', () => HttpResponse.json([])),
  );
  renderPage('/loyalty', '/loyalty', <LoyaltyPage />);
  expect((await screen.findByRole('progressbar')).getAttribute('aria-valuenow')).toBe('50');
  expect(screen.getByText(/Còn 30 điểm để đổi quà/)).toBeTruthy();
  expect(screen.getByText(/1.000.000.*lên hạng Vàng/)).toBeTruthy();
});

it('lưu thông tin cá nhân, ẩn mục xuất hóa đơn mặc định, kiểm tra xác nhận mật khẩu và gửi đổi mật khẩu', async () => {
  login();
  let saved: Record<string, unknown> = {};
  let password: Record<string, unknown> = {};
  server.use(
    http.get('*/api/customer/me', () => HttpResponse.json(profile)),
    http.patch('*/api/customer/me', async ({ request }) => { saved = await request.json() as Record<string, unknown>; return HttpResponse.json({ ...profile, ...saved }); }),
    http.put('*/api/customer/me/password', async ({ request }) => { password = await request.json() as Record<string, unknown>; return new HttpResponse(null, { status: 200 }); }),
  );
  renderPage('/profile', '/profile', <ProfilePage />);
  const user = userEvent.setup();
  expect(await screen.findByLabelText('Họ tên')).toBeTruthy();
  expect(screen.queryByText('Thông tin xuất hóa đơn mặc định')).toBeNull();
  expect(screen.queryByLabelText('Email hóa đơn')).toBeNull();
  await user.click(screen.getByRole('button', { name: 'Lưu thông tin' }));
  await waitFor(() => expect(saved).toMatchObject({ birthday: '2000-01-01', avatarUrl: 'avatar' }));
  await user.type(screen.getByLabelText('Mật khẩu hiện tại'), 'oldpassword');
  await user.type(screen.getByLabelText('Mật khẩu mới'), 'newpassword');
  await user.type(screen.getByLabelText('Xác nhận mật khẩu mới'), 'notmatching');
  await user.click(screen.getByRole('button', { name: 'Lưu mật khẩu' }));
  expect(screen.getByRole('alert').textContent).toContain('không khớp');
  await user.clear(screen.getByLabelText('Xác nhận mật khẩu mới'));
  await user.type(screen.getByLabelText('Xác nhận mật khẩu mới'), 'newpassword');
  await user.click(screen.getByRole('button', { name: 'Lưu mật khẩu' }));
  await waitFor(() => expect(password).toEqual({ currentPassword: 'oldpassword', newPassword: 'newpassword' }));
});

it('đánh dấu đã đọc và tải lại hồ sơ để đồng bộ số chưa đọc', async () => {
  login();
  let reads = 0;
  server.use(
    http.get('*/api/customer/notifications', () => HttpResponse.json([{ id: 1, title: 'Đơn mới', body: 'Nội dung', readAt: reads ? '2026-12-02T00:00:00Z' : null, createdAt: '2026-12-02T00:00:00Z' }])),
    http.post('*/api/customer/notifications/read', () => { reads++; return new HttpResponse(null, { status: 200 }); }),
  );
  renderPage('/notifications', '/notifications', <NotificationsPage />);
  await userEvent.click(await screen.findByRole('button', { name: 'Đánh dấu đã đọc tất cả' }));
  expect(await screen.findByText('Đã đọc')).toBeTruthy();
});

it('hiển thị thời gian, điểm dự kiến và lịch sử trạng thái từ tracking', async () => {
  server.use(http.get('*/api/public/orders/:token', () => HttpResponse.json({
    guestToken: 'abc', code: 'A1', channel: 'TAKEAWAY', status: 'PREPARING', paymentStatus: 'PAID',
    ordersAhead: 2, queueNumber: 3, estimatedWaitMinutes: 20, estimatedPoints: 5, cupName: 'An',
    pickupAt: '2026-12-02T12:00:00+07:00', createdAt: '2026-12-02T10:00:00+07:00',
    timeline: [{ status: 'PREPARING', changedAt: '2026-12-02T11:00:00+07:00' }], items: [], total: 50000,
  })));
  renderPage('/orders/abc', '/orders/:guestToken', <OrderTrackingPage />);
  expect(await screen.findByText('Thời gian chờ ước tính: 20 phút')).toBeTruthy();
  expect(screen.getByText(/Nhận 5 điểm/)).toBeTruthy();
  expect(screen.getByText('Tên trên ly: An')).toBeTruthy();
  expect(screen.getByText(/11:00 02\/12\/2026/)).toBeTruthy();
});

it('liên kết theo dõi sử dụng guestToken của đơn', async () => {
  login();
  server.use(http.get('*/api/customer/orders', () => HttpResponse.json([{ id: 1, code: 'A1', status: 'PENDING', guestToken: 'secret', createdAt: '2026-12-02T00:00:00Z', total: 0, items: [] }])));
  renderPage('/orders', '/orders', <OrderHistoryPage />);
  expect((await screen.findByRole('link', { name: 'Theo dõi' })).getAttribute('href')).toBe('/orders/secret');
});
