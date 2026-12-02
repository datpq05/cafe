import { expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/msw';
import { AdminCategoriesPage, AdminOptionsPage, AdminProductsPage } from './AdminCatalogPages';

function show(page: React.ReactNode) {
  return render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><MemoryRouter>{page}</MemoryRouter></QueryClientProvider>);
}

it('nhân bản món và đổi trạng thái qua API', async () => {
  const duplicate = vi.fn();
  const status = vi.fn();
  server.use(
    http.get('*/api/admin/products', () => HttpResponse.json({ items: [{ id: 1, sku: 'CF', name: 'Cà phê', categoryId: 1, categoryName: 'Cà phê', status: 'ACTIVE', variants: [] }] })),
    http.get('*/api/admin/categories', () => HttpResponse.json([])),
    http.post('*/api/admin/products/1/duplicate', () => { duplicate(); return HttpResponse.json({}); }),
    http.patch('*/api/admin/products/1/status', async ({ request }) => { status(await request.json()); return HttpResponse.json({}); }),
  );
  show(<AdminProductsPage />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Nhân bản Cà phê' }));
  await waitFor(() => expect(duplicate).toHaveBeenCalledOnce());
  await user.selectOptions(screen.getByLabelText('Trạng thái Cà phê'), 'SOLD_OUT');
  await waitFor(() => expect(status).toHaveBeenCalledWith({ status: 'SOLD_OUT' }));
});

it('sắp thứ tự danh mục theo danh sách server', async () => {
  const reorder = vi.fn();
  server.use(
    http.get('*/api/admin/categories', () => HttpResponse.json([{ id: 1, name: 'A' }, { id: 2, name: 'B' }])),
    http.put('*/api/admin/categories/order', async ({ request }) => { reorder(await request.json()); return HttpResponse.json([]); }),
  );
  show(<AdminCategoriesPage />);
  await userEvent.click(await screen.findByRole('button', { name: 'Lên B' }));
  await waitFor(() => expect(reorder).toHaveBeenCalledWith({ categoryIds: [2, 1] }));
});

it('tải và lưu công thức tùy chọn, giữ cả tỷ lệ', async () => {
  const save = vi.fn();
  server.use(
    http.get('*/api/admin/option-groups', () => HttpResponse.json([{ id: 1, name: 'Topping', kind: 'MULTI', minSelect: 0, maxSelect: 3 }])),
    http.get('*/api/admin/option-values', () => HttpResponse.json([{ id: 2, groupId: 1, name: 'Kem', price: 5000, isDefault: false, available: true, displayOrder: 0 }])),
    http.get('*/api/admin/option-values/2/recipe', () => HttpResponse.json({ optionValueId: 2, optionValueName: 'Kem', items: [{ ingredientId: 3, quantity: 10 }], scales: [{ ingredientId: 4, percent: 50 }] })),
    http.put('*/api/admin/option-values/2/recipe', async ({ request }) => { save(await request.json()); return HttpResponse.json({}); }),
  );
  show(<AdminOptionsPage />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Công thức Kem' }));
  await screen.findByLabelText('Định lượng');
  await user.click(screen.getByRole('button', { name: 'Lưu công thức' }));
  await user.click(screen.getAllByRole('button', { name: 'Lưu công thức' }).at(-1)!);
  await waitFor(() => expect(save).toHaveBeenCalledWith({ items: [{ ingredientId: 3, quantity: 10 }], scales: [{ ingredientId: 4, percent: 50 }] }));
});
