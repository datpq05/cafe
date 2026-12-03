import { afterEach, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { useCustomerSession } from '../../stores/customerSession';
import { CustomerLoginPage } from './CustomerLoginPage';
import { ActivatePage } from './ActivatePage';

const result = { accessToken: 'test-token', expiresAt: '2099-01-01T00:00:00Z', customer: { id: 7, fullName: 'An', phone: '0901234567', hasPassword: true } };
function renderAt(path: string) {
  render(<Providers><MemoryRouter initialEntries={[path]}><Routes><Route path="/login" element={<CustomerLoginPage />} /><Route path="/activate" element={<ActivatePage />} /><Route path="/" element={<h1>Trang chủ</h1>} /></Routes></MemoryRouter></Providers>);
}
afterEach(() => useCustomerSession.getState().logout());
async function fillRegistration(user: ReturnType<typeof userEvent.setup>) {
  await user.click(screen.getByRole('tab', { name: 'Đăng ký' }));
  await user.type(screen.getByLabelText('Số điện thoại'), '0901234567');
  await user.type(screen.getByLabelText('Họ tên'), 'Nguyễn An');
  await user.type(screen.getByLabelText('Email'), 'an@example.com');
  await user.type(screen.getByLabelText('Mật khẩu', { exact: true }), 'matkhau123');
  await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'matkhau123');
}
it('đăng ký, xác nhận mã email và đăng nhập', async () => {
  let body: unknown;
  server.use(http.post('*/api/customer/auth/register', async ({ request }) => { body = await request.json(); return HttpResponse.json({ sent: true, expiresInSeconds: 600, maskedEmail: 'an***@example.com' }); }),
    http.post('*/api/customer/auth/register/verify', async ({ request }) => { expect(await request.json()).toEqual({ phone: '0901234567', email: 'an@example.com', code: '123456' }); return HttpResponse.json(result); }));
  renderAt('/login'); const user = userEvent.setup(); await fillRegistration(user);
  await user.click(screen.getByRole('button', { name: 'Đăng ký' }));
  expect(await screen.findByText(/an\*\*\*@example.com/)).toBeTruthy();
  expect(body).toEqual({ phone: '0901234567', fullName: 'Nguyễn An', email: 'an@example.com', password: 'matkhau123' });
  await user.type(screen.getByLabelText('Mã xác nhận'), '123456');
  await user.click(screen.getByRole('button', { name: 'Xác nhận đăng ký' }));
  expect(await screen.findByRole('heading', { name: 'Trang chủ' })).toBeTruthy();
  expect(useCustomerSession.getState().session?.accessToken).toBe('test-token');
});
it('tài khoản đã đăng ký có nút chuyển sang đăng nhập hoặc quên mật khẩu', async () => {
  server.use(http.post('*/api/customer/auth/register', () => HttpResponse.json({ code: 'CUSTOMER_ALREADY_REGISTERED', message: 'conflict' }, { status: 409 })));
  renderAt('/login'); const user = userEvent.setup(); await fillRegistration(user); await user.click(screen.getByRole('button', { name: 'Đăng ký' }));
  expect((await screen.findByRole('alert')).textContent).toContain('Số điện thoại đã có tài khoản');
  await user.click(screen.getByRole('button', { name: 'Quên mật khẩu' }));
  expect(screen.getByRole('tab', { name: 'Quên mật khẩu' }).getAttribute('aria-selected')).toBe('true');
});
it('kích hoạt bằng liên kết không yêu cầu nhập mã', async () => {
  const token = 'a'.repeat(43);
  server.use(http.post('*/api/customer/auth/activate-link', async ({ request }) => { expect(await request.json()).toEqual({ phone: '0901234567', token, password: 'matkhau123' }); return HttpResponse.json(result); }));
  renderAt(`/activate#phone=0901234567&token=${token}`); const user = userEvent.setup();
  expect(screen.queryByLabelText('Mã xác nhận')).toBeNull();
  await user.type(screen.getByLabelText('Mật khẩu', { exact: true }), 'matkhau123'); await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'matkhau123'); await user.click(screen.getByRole('button', { name: 'Kích hoạt' }));
  expect(await screen.findByRole('heading', { name: 'Trang chủ' })).toBeTruthy();
});
it('không gọi đăng ký khi mật khẩu nhập lại sai', async () => {
  const request = vi.fn(); server.use(http.post('*/api/customer/auth/register', () => { request(); return HttpResponse.json({}); }));
  renderAt('/login'); const user = userEvent.setup(); await fillRegistration(user); await user.clear(screen.getByLabelText('Nhập lại mật khẩu')); await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'khongkhop'); await user.click(screen.getByRole('button', { name: 'Đăng ký' }));
  await waitFor(() => expect(screen.getByRole('alert').textContent).toContain('không khớp')); expect(request).not.toHaveBeenCalled();
});
it('không gọi đăng ký khi email sai', async () => {
  const request = vi.fn(); server.use(http.post('*/api/customer/auth/register', () => { request(); return HttpResponse.json({}); }));
  renderAt('/login'); const user = userEvent.setup(); await fillRegistration(user);
  await user.clear(screen.getByLabelText('Email')); await user.type(screen.getByLabelText('Email'), 'email-sai');
  await user.click(screen.getByRole('button', { name: 'Đăng ký' }));
  expect((await screen.findByRole('alert')).textContent).toContain('Email không hợp lệ'); expect(request).not.toHaveBeenCalled();
});
