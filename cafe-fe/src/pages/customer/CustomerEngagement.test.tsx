import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { AppRoutes } from '../../app/router';
import { server } from '../../test/msw';
import { useCustomerSession } from '../../stores/customerSession';

function renderAt(path: string) {
  return render(
    <Providers>
      <MemoryRouter initialEntries={[path]}>
        <AppRoutes />
      </MemoryRouter>
    </Providers>,
  );
}

afterEach(() => {
  useCustomerSession.getState().logout();
  useCustomerSession.getState().setPendingFavorite(null);
  window.localStorage.clear();
  window.sessionStorage.clear();
});

it('trang chủ hiển thị bán chạy, món mới và thích món khi chưa đăng nhập sẽ mời đăng nhập rồi lưu yêu thích', async () => {
  let favorited = false;
  server.use(
    http.get('*/api/menu/categories', () => HttpResponse.json([{ id: 1, name: 'Cà phê', description: null, imageUrl: null }])),
    http.get('*/api/menu/products', () =>
      HttpResponse.json({
        items: [
          { id: 1, sku: 'CF1', name: 'Latte Nóng', description: null, imageUrl: null, badge: 'BEST', status: 'ACTIVE', categoryId: 1, categoryName: 'Cà phê', variants: [{ id: 10, name: 'M', price: 55000 }] },
          { id: 2, sku: 'CF2', name: 'Matcha Mới', description: null, imageUrl: null, badge: 'NEW', status: 'ACTIVE', categoryId: 1, categoryName: 'Cà phê', variants: [{ id: 20, name: 'M', price: 59000 }] },
        ],
        page: 0,
        size: 20,
        total: 2,
      }),
    ),
    http.get('*/api/menu/products/1', () =>
      HttpResponse.json({
        id: 1,
        sku: 'CF1',
        name: 'Latte Nóng',
        description: 'Thơm béo',
        imageUrl: null,
        badge: 'BEST',
        status: 'ACTIVE',
        categoryId: 1,
        categoryName: 'Cà phê',
        variants: [{ id: 10, name: 'M', price: 55000 }],
      }),
    ),
    http.post('*/api/customer/auth/login', () =>
      HttpResponse.json({
        accessToken: 'cust-tok',
        expiresAt: '2099-01-01T00:00:00Z',
        customer: {
          id: 7, fullName: 'Minh', phone: '0909', email: null, avatarUrl: null, birthday: null,
          address: null, taxCode: null, companyName: null, pointsBalance: 10, totalSpent: 0,
          tierCode: 'BRONZE', tierName: 'Đồng', tierDiscountPercent: 0, active: true, hasPassword: true,
        },
      }),
    ),
    http.put('*/api/customer/favorites/1', () => {
      favorited = true;
      return new HttpResponse(null, { status: 200 });
    }),
  );

  renderAt('/');
  expect(await screen.findByText('Bán chạy')).toBeTruthy();
  expect(screen.getByText('Món mới')).toBeTruthy();

  renderAt('/menu/1');
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Yêu thích' }));

  expect(await screen.findByRole('heading', { name: 'Đăng nhập khách hàng' })).toBeTruthy();
  await user.click(screen.getByRole('tab', { name: 'Đăng nhập' }));
  await user.type(screen.getByLabelText('Số điện thoại'), '0909123456');
  await user.type(screen.getByLabelText('Mật khẩu'), 'secret123');
  await user.click(screen.getByRole('button', { name: 'Đăng nhập' }));

  await waitFor(() => expect(favorited).toBe(true));
});
