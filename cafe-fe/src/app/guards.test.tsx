import { afterEach, expect, it } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Link, MemoryRouter, useLocation } from 'react-router';
import { http, HttpResponse } from 'msw';
import { server } from '../test/msw';
import { AppRoutes } from './router';
import { useSession } from '../stores/session';
import { useCart } from '../stores/cart';
import { http as api, AUTH_TOKEN_STORAGE_KEY } from '../services/http';
import { Providers } from './providers';

const session = {
  accessToken: 'test-token', expiresAt: '2099-01-01T00:00:00Z',
  employee: { id: 1, code: 'NV1', fullName: 'Nhân viên', position: 'Phục vụ', permissions: ['ORDER_CREATE'] },
};
function CurrentPath() {
  const { pathname, search, hash } = useLocation();
  return <><output aria-label="Đường dẫn hiện tại">{pathname}{search}{hash}</output>
    <Link to="/checkout?step=2#address">Mở trang khách</Link><Link to="/unknown">Mở đường dẫn khác</Link></>;
}
function open(path: string) {
  render(<Providers><MemoryRouter initialEntries={[path]}><AppRoutes /><CurrentPath /></MemoryRouter></Providers>);
}
afterEach(() => {
  useSession.getState().logout();
  useCart.getState().clear();
});
const items = [{ productId: 1, variantId: 2, optionIds: [], quantity: 1, notes: '' }];

it('giữ đường dẫn đầy đủ rồi quay lại sau khi đăng nhập', async () => {
  server.use(http.post('*/api/auth/login', async ({ request }) => {
    expect(await request.json()).toEqual({ username: 'nv1', password: 'test-only' });
    return HttpResponse.json(session);
  }));
  const destination = '/pos/orders?status=READY#list';
  open(destination);
  expect(screen.getByRole('status', { name: 'Đường dẫn hiện tại' }).textContent).toBe(`/pos/login?returnTo=${encodeURIComponent(destination)}`);
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('Tên đăng nhập'), 'nv1');
  await user.type(screen.getByLabelText('Mật khẩu'), 'test-only');
  await user.click(screen.getByRole('button', { name: 'Đăng nhập' }));
  await screen.findByRole('heading', { name: 'Đơn hàng' });
  expect(screen.getByRole('status', { name: 'Đường dẫn hiện tại' }).textContent).toBe(destination);
  expect(sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBe(session.accessToken);
});

it('chặn đường dẫn và ẩn liên kết khi thiếu quyền', () => {
  useSession.getState().start(session);
  open('/admin/payroll');
  expect(screen.getByRole('heading', { name: 'Không có quyền' })).toBeTruthy();
  expect(screen.queryByRole('link', { name: 'Bảng lương' })).toBeNull();
});

it('cho phép vào trang có quyền, đăng xuất vẫn giữ giỏ', async () => {
  useSession.getState().start(session);
  useCart.getState().add(items[0]);
  open('/pos');
  expect(screen.getByRole('heading', { name: 'Bán hàng' })).toBeTruthy();
  await userEvent.click(screen.getByRole('button', { name: 'Đăng xuất' }));
  expect(screen.getByRole('heading', { name: 'Đăng nhập nhân viên' })).toBeTruthy();
  expect(sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBeNull();
  expect(useCart.getState().cartItems).toEqual(items);
});

it.each([[401, 'Tên đăng nhập hoặc mật khẩu không đúng.'], [423, 'Tài khoản tạm khóa, thử lại sau.']] as const)(
  'hiện lỗi đăng nhập %i và giữ dữ liệu đã nhập', async (status, message) => {
    server.use(http.post('*/api/auth/login', () => HttpResponse.json({ message: 'Chi tiết nội bộ' }, { status })));
    open('/pos/login');
    const user = userEvent.setup();
    await user.type(screen.getByLabelText('Tên đăng nhập'), 'nv1');
    await user.type(screen.getByLabelText('Mật khẩu'), 'test-only');
    await user.click(screen.getByRole('button', { name: 'Đăng nhập' }));
    expect((await screen.findByRole('alert')).textContent).toBe(message);
    expect(screen.getByDisplayValue('nv1')).toBeTruthy();
  },
);

it('hết phiên trong lúc gọi API: về đăng nhập, giữ đường dẫn', async () => {
  useSession.getState().start(session);
  server.use(http.get('*/api/auth/me', () => new HttpResponse(null, { status: 401 })));
  useCart.getState().add(items[0]);
  open('/pos/orders');
  await act(async () => { await expect(api.get('/api/auth/me')).rejects.toMatchObject({ status: 401 }); });
  expect(screen.getByRole('status', { name: 'Đường dẫn hiện tại' }).textContent).toBe('/pos/login?returnTo=%2Fpos%2Forders');
  expect(useSession.getState().session).toBeNull();
  expect(sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBeNull();
  expect(useCart.getState().cartItems).toEqual(items);
});

it.each(['https://evil.com', '//evil.com'])('bỏ qua returnTo ngoài origin: %s', (target) => {
  useSession.getState().start(session);
  open('/pos/login?returnTo=' + encodeURIComponent(target));
  expect(screen.getByRole('status', { name: 'Đường dẫn hiện tại' }).textContent).toBe('/pos');
});
it('hiện mục lương và mở bảng lương khi có PAYROLL_VIEW', () => {
  useSession.getState().start({ ...session, employee: { ...session.employee, permissions: ['PAYROLL_VIEW'] } });
  open('/admin/payroll');
  expect(screen.getByRole('link', { name: 'Bảng lương' }).getAttribute('aria-current')).toBe('page');
  expect(screen.getByRole('heading', { name: 'Bảng lương' })).toBeTruthy();
});
it('mất mạng khi đăng nhập giữ cả hai ô đã nhập', async () => {
  server.use(http.post('*/api/auth/login', () => HttpResponse.error()));
  open('/pos/login');
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('Tên đăng nhập'), 'nv1');
  await user.type(screen.getByLabelText('Mật khẩu'), 'test-only');
  await user.click(screen.getByRole('button', { name: 'Đăng nhập' }));
  expect((await screen.findByRole('alert')).textContent).toContain('kết nối');
  expect(screen.getByDisplayValue('nv1')).toBeTruthy();
  expect(screen.getByDisplayValue('test-only')).toBeTruthy();
});
it.each([['Mở trang khách', '/checkout?step=2#address'], ['Mở đường dẫn khác', '/unknown']])(
  '401 đến sau khi chuyển trang: %s', async (link, destination) => {
  useCart.getState().add(items[0]);
  useSession.getState().start(session);
  let respond!: (value: Response) => void;
  const response = new Promise<Response>(resolve => { respond = resolve; });
  server.use(http.get('*/api/auth/me', () => response));
  open('/pos/orders?status=READY#list');
  const request = api.get('/api/auth/me');
  await userEvent.click(screen.getByRole('link', { name: link }));
  await act(async () => {
    respond(new HttpResponse(null, { status: 401 }));
    await expect(request).rejects.toMatchObject({ status: 401 });
  });
  expect(screen.getByRole('status', { name: 'Đường dẫn hiện tại' }).textContent).toBe(`/pos/login?returnTo=${encodeURIComponent(destination)}`);
  expect(useCart.getState().cartItems).toEqual(items);
  await act(() => useSession.getState().start(session));
  expect(screen.getByRole('status', { name: 'Đường dẫn hiện tại' }).textContent).toBe(destination);
});
