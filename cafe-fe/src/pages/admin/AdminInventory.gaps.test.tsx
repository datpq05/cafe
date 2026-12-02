import { expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { AdminInventoryPage, AdminReceiptsPage, AdminWastePage } from './AdminInventoryPages';

it('hiển thị gợi ý và lưu mức tồn tối thiểu theo máy chủ', async () => {
  let minimum = 5;
  const ingredient = () => ({ id: 1, code: 'CF', name: 'Cà phê', kind: 'RAW', unit: 'g', onHand: 2, stockValue: 100, unitCost: 1.25, minStock: minimum, wasteLimitPercent: 0, active: true, stockState: 'LOW', purchaseUnits: [] });
  server.use(
    http.get('*/api/admin/ingredients', () => HttpResponse.json([ingredient()])),
    http.get('*/api/admin/ingredients/suggestions', () => HttpResponse.json([{ ingredientId: 1, name: 'Cà phê', neededBaseQty: 3, unit: 'g' }])),
    http.get('*/api/admin/ingredients/1', () => HttpResponse.json(ingredient())),
    http.get('*/api/admin/ingredients/1/movements', () => HttpResponse.json({ items: { items: [], page: 0, size: 20, total: 0 } })),
    http.put('*/api/admin/ingredients/1', async ({ request }) => { const body = await request.json() as { minStock: number }; minimum = body.minStock; return HttpResponse.json(ingredient()); }),
  );
  render(<Providers><MemoryRouter><AdminInventoryPage /></MemoryRouter></Providers>);
  expect(await screen.findByText(/Gợi ý nhập hàng/)).toBeTruthy();
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Cà phê' }));
  const input = await screen.findByLabelText('Mức tối thiểu');
  await user.clear(input);
  await user.type(input, '8');
  await user.click(screen.getByRole('button', { name: 'Lưu nguyên liệu' }));
  expect(await screen.findByText('Đã lưu nguyên liệu.')).toBeTruthy();
  expect(minimum).toBe(8);
});

it('hiển thị báo cáo hao hụt từ máy chủ', async () => {
  server.use(
    http.get('*/api/admin/stock-documents', () => HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })),
    http.get('*/api/admin/stock/waste-report', () => HttpResponse.json([{ ingredientId: 1, name: 'Sữa', wasteQty: 2, countShortageQty: 1, unit: 'ml', lossPercent: 3, overLimit: true }])),
  );
  render(<Providers><MemoryRouter><AdminWastePage /></MemoryRouter></Providers>);
  expect(await screen.findByText(/Sữa: xuất hủy 2 ml/)).toBeTruthy();
  expect(screen.getByText(/Vượt định mức/)).toBeTruthy();
});

it('chỉ hủy phiếu sau xác nhận và hiển thị lỗi máy chủ', async () => {
  let calls = 0;
  server.use(
    http.get('*/api/admin/stock-documents', () => HttpResponse.json({ items: [{ id: 10, code: 'PN10', status: 'DRAFT', createdAt: '2026-12-02T01:00:00Z', totalAmount: 0 }], page: 0, size: 20, total: 1 })),
    http.get('*/api/admin/ingredients', () => HttpResponse.json([])),
    http.get('*/api/admin/stock-documents/10', () => HttpResponse.json({ id: 10, code: 'PN10', kind: 'RECEIPT', status: 'DRAFT', reason: null, lines: [] })),
    http.post('*/api/admin/stock-documents/10/cancel', () => { calls++; return HttpResponse.json({ code: 'STOCK_DOC_LOCKED', message: 'Phiếu đã khóa' }, { status: 409 }); }),
  );
  render(<Providers><MemoryRouter><AdminReceiptsPage /></MemoryRouter></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'PN10' }));
  await user.click(await screen.findByRole('button', { name: 'Hủy phiếu' }));
  expect(calls).toBe(0);
  await user.click(screen.getByRole('button', { name: 'Xác nhận hủy phiếu' }));
  expect(await screen.findByRole('alert')).toHaveProperty('textContent', 'Phiếu đã khóa');
  expect(calls).toBe(1);
});
