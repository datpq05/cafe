import { expect, it } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { AdminStocktakesPage } from './AdminInventoryPages';

it('gửi actualQuantity và khóa gửi khi chưa lưu; khóa số đếm đã gửi', async () => {
  let body: unknown;
  let status = 'DRAFT';
  const doc = () => ({ id: 10, code: 'KK10', kind: 'COUNT', status, reason: '', lines: [{ id: 1, ingredientId: 1, ingredientName: 'Cà phê', quantity: null, actualQuantity: 5 }] });
  server.use(
    http.get('*/api/admin/ingredients', () => HttpResponse.json([{ id: 1, name: 'Cà phê', unit: 'g' }])),
    http.get('*/api/admin/stock-documents', () => HttpResponse.json({ items: [doc()], total: 1 })),
    http.get('*/api/admin/stock-documents/10', () => HttpResponse.json(doc())),
    http.post('*/api/admin/stock-documents', async ({ request }) => { body = await request.json(); return HttpResponse.json(doc()); }),
    http.put('*/api/admin/stock-documents/10', async ({ request }) => HttpResponse.json({ ...doc(), ...(await request.json() as object) })),
    http.post('*/api/admin/stock-documents/10/submit', () => { status = 'SUBMITTED'; return HttpResponse.json(doc()); }),
  );
  render(<Providers><AdminStocktakesPage /></Providers>);
  const user = userEvent.setup();
  await screen.findByRole('option', { name: 'Cà phê (g)' });
  await user.selectOptions(screen.getByLabelText('Chọn nguyên liệu kiểm kê'), '1');
  await user.type(screen.getByLabelText('Số lượng thực tế đếm được'), '5');
  await user.click(screen.getByRole('button', { name: 'Lưu phiếu kiểm kho' }));
  await waitFor(() => expect(body).toMatchObject({ kind: 'COUNT', lines: [{ ingredientId: 1, actualQuantity: 5 }] }));
  expect((body as { lines: object[] }).lines[0]).not.toHaveProperty('quantity');
  await user.click(await screen.findByRole('button', { name: 'KK10' }));
  const input = await screen.findByLabelText('Số lượng thực tế');
  await user.clear(input);
  await user.type(input, '6');
  expect((screen.getByRole('button', { name: 'Gửi duyệt' }) as HTMLButtonElement).disabled).toBe(true);
  await user.click(screen.getByRole('button', { name: 'Lưu phiếu' }));
  await waitFor(() => expect((screen.getByRole('button', { name: 'Gửi duyệt' }) as HTMLButtonElement).disabled).toBe(false));
  await user.click(screen.getByRole('button', { name: 'Gửi duyệt' }));
  await screen.findByText('Số lượng thực tế: 5');
  expect(screen.queryByLabelText('Số lượng thực tế')).toBeNull();
  expect(screen.getByText(/phiếu điều chỉnh có lý do/)).toBeTruthy();
});
