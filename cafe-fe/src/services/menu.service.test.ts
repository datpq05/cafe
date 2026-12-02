import { http, HttpResponse } from 'msw';
import { expect, it } from 'vitest';
import { server } from '../test/msw';
import { httpMenu } from './menu.service';

it('đọc danh mục, gửi q/categoryId/page/size và đọc chi tiết theo id', async () => {
  const categories = [{ id: 1, name: 'Cà phê', description: null, imageUrl: null }];
  const item = { id: 7, name: 'Bạc xỉu', categoryId: 1, categoryName: 'Cà phê', sku: 'BX',
    description: null, imageUrl: null, badge: null, status: 'SOLD_OUT', variants: [{ id: 10, name: 'Nhỏ', price: 49000 }] };
  const page = { items: [item], page: 1, size: 2, total: 3 };
  server.use(http.get('*/api/menu/categories', () => HttpResponse.json(categories)),
    http.get('*/api/menu/products', ({ request }) => {
      expect(Object.fromEntries(new URL(request.url).searchParams)).toEqual({ categoryId: '1', q: '100% xỉu', page: '1', size: '2' });
      return HttpResponse.json(page);
    }), http.get('*/api/menu/products/7', () => HttpResponse.json(item)));
  expect(await httpMenu.categories()).toEqual(categories);
  expect(await httpMenu.products({ categoryId: 1, q: '100% xỉu', page: 1, size: 2 })).toEqual(page);
  expect(await httpMenu.product(7)).toEqual(item);
});
it('giữ mã lỗi 404 và nhận tín hiệu hủy', async () => {
  server.use(http.get('*/api/menu/products/999', () => HttpResponse.json({ code: 'NOT_FOUND' }, { status: 404 })));
  await expect(httpMenu.product(999)).rejects.toMatchObject({ status: 404, code: 'NOT_FOUND' });
  await expect(httpMenu.products({}, AbortSignal.abort())).rejects.toMatchObject({ code: 'ABORTED' });
});

it('bản mock cũng lọc theo danh mục và tên, phân trang, trả 404 và hủy được', async () => {
  const { mockMenu } = await import('./menu.mock');
  const [category] = await mockMenu.categories();
  const page = await mockMenu.products({ categoryId: category.id, q: 'XỈU', size: 1 });
  expect(page).toMatchObject({ page: 0, size: 1, total: 1 });
  expect(await mockMenu.product(page.items[0].id)).toEqual(page.items[0]);
  expect((await mockMenu.products({ categoryId: category.id, q: 'XỈU', size: 1, page: 1 })).items).toEqual([]);
  await expect(mockMenu.product(9999)).rejects.toMatchObject({ status: 404 });
  await expect(mockMenu.products({}, AbortSignal.abort())).rejects.toMatchObject({ code: 'ABORTED' });
});
