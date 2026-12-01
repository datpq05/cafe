import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, useLocation } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { AppRoutes } from '../../app/router';
import { server } from '../../test/msw';
import { useCart } from '../../stores/cart';
import type { MenuProduct } from '../../types/menu';

const product: MenuProduct = { id: 1, name: 'Cà phê sữa', categoryId: 1, categoryName: 'Cà phê',
  sku: 'CF1', description: null, imageUrl: null, badge: 'BEST', status: 'ACTIVE',
  variants: [{ id: 3, name: 'Nhỏ', price: 35000 }, { id: 4, name: 'Lớn', price: 45000 }] };
const soldOut = { ...product, id: 2, name: 'Trà đào', status: 'SOLD_OUT' };
function CurrentLocation() {
  const location = useLocation();
  return <output aria-label="Đường dẫn">{location.pathname + location.search}</output>;
}
function openMenu() {
  server.use(http.get('*/api/menu/categories', () => HttpResponse.json([
    { id: 1, name: 'Cà phê', description: null, imageUrl: null },
  ])));
  render(<Providers><MemoryRouter initialEntries={['/menu']}><AppRoutes /><CurrentLocation /></MemoryRouter></Providers>);
}
afterEach(() => useCart.getState().clear());

it('hiện đang tải, thử lại sau lỗi và báo trống', async () => {
  let attempt = 0;
  server.use(http.get('*/api/menu/products', () => ++attempt === 1
    ? HttpResponse.json({ message: 'Không đọc được thực đơn' }, { status: 503 })
    : HttpResponse.json({ items: [], total: 0, page: 0, size: 20 })));
  openMenu();
  expect(screen.getByLabelText('Đang tải thực đơn')).toBeTruthy();
  expect(await screen.findByText('Không đọc được thực đơn')).toBeTruthy();
  await userEvent.click(screen.getByRole('button', { name: 'Thử lại' }));
  expect(await screen.findByText('Không tìm thấy món')).toBeTruthy();
});

it('hủy lượt cũ, chỉ gửi q cuối sau 300 ms, giữ lưới cũ khi gõ và lưu bộ lọc trong URL', async () => {
  const requested: URLSearchParams[] = [];
  let wasAborted = false;
  server.use(http.get('*/api/menu/products', async ({ request }) => {
    const params = new URL(request.url).searchParams;
    requested.push(params);
    if (params.get('q') === 'sữa') {
      await new Promise<void>(resolve => { const t = setTimeout(resolve, 200);
        request.signal.addEventListener('abort', () => { wasAborted = true; clearTimeout(t); resolve(); }, { once: true }); });
    }
    return HttpResponse.json({ items: [product], total: 1, page: 0, size: 20 });
  }));
  openMenu();
  const user = userEvent.setup();
  expect(await screen.findByText(product.name)).toBeTruthy();
  await user.type(screen.getByLabelText('Tìm món'), 'sữa');
  expect(screen.queryByLabelText('Đang tải thực đơn')).toBeNull();
  expect(screen.getByText(product.name)).toBeTruthy();
  expect(requested).toHaveLength(1);
  await waitFor(() => expect(requested).toHaveLength(2));
  await user.click(await screen.findByRole('button', { name: 'Cà phê' }));
  await waitFor(() => expect(requested).toHaveLength(3));
  expect(Object.fromEntries(requested[2])).toEqual({ q: 'sữa', categoryId: '1', page: '0', size: '20' });
  const location = new URL(screen.getByLabelText('Đường dẫn').textContent!, 'http://localhost');
  expect(Object.fromEntries(location.searchParams)).toEqual({ q: 'sữa', categoryId: '1' });
  expect(wasAborted).toBe(true);
  expect(screen.queryByRole('alert')).toBeNull();
});

it('đổi trang trong lúc chờ debounce vẫn gửi q đúng', async () => {
  const requested: URLSearchParams[] = [];
  server.use(http.get('*/api/menu/products', ({ request }) => {
    requested.push(new URL(request.url).searchParams);
    return HttpResponse.json({ items: [product], total: 50, page: 0, size: 20 });
  }));
  openMenu();
  const user = userEvent.setup();
  expect(await screen.findByText(product.name)).toBeTruthy();
  await user.type(screen.getByLabelText('Tìm món'), 'cf');
  await user.click(screen.getByRole('button', { name: /Trang sau|Sau|Tiếp/ }));
  await waitFor(() => expect(requested.at(-1)?.get('page')).toBe('1'));
  await waitFor(() => expect(requested.at(-1)?.get('q')).toBe('cf'));
  expect(requested.at(-1)?.get('page')).toBe('1');
});

it('hiện Toast khi thêm nhanh', async () => {
  server.use(http.get('*/api/menu/products', () => HttpResponse.json({ items: [product], total: 1, page: 0, size: 20 })));
  render(<Providers><MemoryRouter initialEntries={['/menu']}><AppRoutes /></MemoryRouter></Providers>);
  server.use(http.get('*/api/menu/categories', () => HttpResponse.json({ message: 'Lỗi danh mục' }, { status: 503 })));
  await userEvent.click(await screen.findByRole('button', { name: 'Thêm Cà phê sữa vào giỏ' }));
  expect((await screen.findByText('Đã thêm Cà phê sữa vào giỏ'))).toBeTruthy();
});

it('trang chi tiết món 404 báo không tìm thấy', async () => {
  server.use(http.get('*/api/menu/products', () => HttpResponse.json({ items: [], total: 0, page: 0, size: 20 })),
    http.get('*/api/menu/products/9', () => HttpResponse.json({ message: 'x' }, { status: 404 })),
    http.get('*/api/menu/categories', () => HttpResponse.json([])));
  render(<Providers><MemoryRouter initialEntries={['/menu/9']}><AppRoutes /></MemoryRouter></Providers>);
  expect(await screen.findByText('Món này không còn trong thực đơn.')).toBeTruthy();
});

it('ngăn thêm món hết, chọn cỡ còn bán và xem giỏ với giá của cỡ đã chọn', async () => {
  server.use(http.get('*/api/menu/products', () => HttpResponse.json({ items: [product, soldOut], total: 2, page: 0, size: 20 })),
    http.get('*/api/menu/products/1', () => HttpResponse.json(product)),
    http.get('*/api/menu/products/2', () => HttpResponse.json(soldOut)));
  openMenu();
  const user = userEvent.setup();
  expect(await screen.findByText('Hết món')).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Thêm Trà đào vào giỏ' }).hasAttribute('disabled')).toBe(true);
  await user.click(screen.getByRole('button', { name: product.name }));
  await user.click(await screen.findByRole('button', { name: /Lớn ·/ }));
  await user.click(screen.getByLabelText('Tăng số lượng'));
  await user.type(screen.getByLabelText('Ghi chú cho quán'), 'Ít đá');
  await user.click(screen.getByRole('button', { name: /Thêm vào giỏ · 90.000/ }));
  expect(useCart.getState().cartItems).toEqual([{ productId: 1, variantId: 4, optionIds: [], quantity: 2, notes: 'Ít đá' }]);
  await user.click(screen.getByRole('button', { name: /Xem giỏ/ }));
  expect(await screen.findByText(/Tạm tính: 90.000/)).toBeTruthy();
  expect(screen.getByText('Ghi chú: Ít đá')).toBeTruthy();
});
