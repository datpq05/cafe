import { afterEach, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import type { MenuProduct } from '../../types/menu';
import { ProductDetailModal } from './ProductDetailModal';
import { ProductGrid } from './ProductGrid';
import { useCustomerSession } from '../../stores/customerSession';

const product: MenuProduct = {
  id: 12, sku: 'LATTE', name: 'Latte', description: null, imageUrl: null, badge: null,
  categoryId: 1, categoryName: 'Cà phê', status: 'ACTIVE', availableForSale: true,
  variants: [{ id: 42, name: 'M', price: 55000 }],
  optionGroups: [{
    id: 7, name: 'Đường', kind: 'SUGAR', required: true, minSelect: 1, maxSelect: 1,
    values: [
      { id: 18, groupId: 7, name: '50% đường', price: 7000, available: true, displayOrder: 0 },
      { id: 19, groupId: 7, name: '100% đường', price: 0, available: true, displayOrder: 1 },
      { id: 20, groupId: 7, name: 'Đường đặc biệt', price: 5000, available: false, displayOrder: 2 },
    ],
  }],
};
afterEach(() => useCustomerSession.getState().logout());

it('chặn thiếu nhóm bắt buộc, khóa tùy chọn hết hàng; gửi optionValueIds và dùng giá máy chủ', async () => {
  const requests: unknown[] = [];
  server.use(http.post('*/api/public/quote', async ({ request }) => {
    requests.push(await request.json());
    return HttpResponse.json({ items: [{ variantId: 42, quantity: 1, unitPrice: 63000, lineTotal: 63000 }],
      subtotal: 63000, total: 63000, pointsDiscount: 0, promotionDiscount: 0, warnings: [] });
  }));
  const onAdd = vi.fn();
  render(<Providers><ProductDetailModal product={product} onClose={vi.fn()} onAdd={onAdd} /></Providers>);
  const user = userEvent.setup();
  expect(screen.getByRole('button', { name: 'Chưa đủ tùy chọn hoặc món ngừng bán' })).toHaveProperty('disabled', true);
  expect(screen.getByRole('button', { name: /Đường đặc biệt/ })).toHaveProperty('disabled', true);
  expect(requests).toHaveLength(0);
  await user.click(screen.getByRole('button', { name: /50% đường/ }));
  const add = await screen.findByRole('button', { name: /Thêm vào giỏ · 63.000/ });
  await user.click(add);
  expect(requests[0]).toMatchObject({ channel: 'TAKEAWAY', items: [{ variantId: 42, quantity: 1, optionValueIds: [18] }] });
  expect(onAdd).toHaveBeenCalledWith(expect.objectContaining({ variantId: 42, optionIds: [18], optionLabels: ['50% đường'] }));
  await user.click(screen.getByRole('button', { name: /100% đường/ }));
  await waitFor(() => expect(requests).toHaveLength(2));
  expect(requests[1]).toMatchObject({ items: [{ optionValueIds: [19] }] });
});

it('nút thêm nhanh mở chi tiết nếu món có tùy chọn', async () => {
  const onSelect = vi.fn();
  const onQuickAdd = vi.fn();
  render(<ProductGrid products={[product]} onSelect={onSelect} onQuickAdd={onQuickAdd} />);
  await userEvent.click(screen.getByRole('button', { name: 'Thêm Latte vào giỏ' }));
  expect(onSelect).toHaveBeenCalledWith(12);
  expect(onQuickAdd).not.toHaveBeenCalled();
});

it('hiện lỗi báo giá và không cho thêm vào giỏ khi máy chủ từ chối tùy chọn', async () => {
  server.use(http.post('*/api/public/quote', () => HttpResponse.json({
    code: 'OPTION_UNAVAILABLE', message: 'Tùy chọn vừa hết hàng, vui lòng chọn lại.',
  }, { status: 409 })));
  render(<Providers><ProductDetailModal product={product} onClose={vi.fn()} onAdd={vi.fn()} /></Providers>);
  await userEvent.click(screen.getByRole('button', { name: /50% đường/ }));
  expect(await screen.findByRole('alert')).toHaveProperty('textContent', 'Tùy chọn vừa hết hàng, vui lòng chọn lại.');
  expect(screen.getByRole('button', { name: 'Chưa thể tính giá' })).toHaveProperty('disabled', true);
});

it('đổi lựa chọn hủy báo giá đang chạy và không hiển thị tổng của lựa chọn cũ', async () => {
  let started = false;
  let aborted = false;
  server.use(http.post('*/api/public/quote', async ({ request }) => {
    const body = await request.json() as { items: { optionValueIds: number[] }[] };
    const old = body.items[0].optionValueIds.includes(18);
    if (old) {
      started = true;
      await new Promise<void>(resolve => {
        const timer = setTimeout(resolve, 1500);
        request.signal.addEventListener('abort', () => {
          aborted = true;
          clearTimeout(timer);
          resolve();
        }, { once: true });
      });
    }
    return HttpResponse.json({
      items: [{ variantId: 42, quantity: 1, unitPrice: old ? 63000 : 58000, lineTotal: old ? 63000 : 58000 }],
      subtotal: old ? 63000 : 58000, total: old ? 63000 : 58000,
      promotionDiscount: 0, pointsDiscount: 0, warnings: [],
    });
  }));
  render(<Providers><ProductDetailModal product={product} onClose={vi.fn()} onAdd={vi.fn()} /></Providers>);
  const user = userEvent.setup();
  await user.click(screen.getByRole('button', { name: /50% đường/ }));
  await waitFor(() => expect(started).toBe(true));
  await user.click(screen.getByRole('button', { name: /100% đường/ }));
  await waitFor(() => expect(aborted).toBe(true));
  expect(await screen.findByRole('button', { name: /Thêm vào giỏ · 58.000/ })).toHaveProperty('disabled', false);
  expect(screen.queryByRole('button', { name: /Thêm vào giỏ · 63.000/ })).toBeNull();
});
