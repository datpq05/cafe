import { afterEach, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { usePosCart } from '../../stores/posCart';
import { PosMainPage } from './PosMainPage';

afterEach(() => usePosCart.getState().clear());

it('khóa món ngoài giờ và hiển thị thông báo máy chủ khi giờ bán thay đổi', async () => {
  server.use(
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json(null)),
    http.get('*/api/pos/tables', () => HttpResponse.json([])),
    http.get('*/api/menu/categories', () => HttpResponse.json([])),
    http.get('*/api/menu/products', () => HttpResponse.json({ items: [
      { id: 1, name: 'Trà', status: 'ACTIVE', availableForSale: false, variants: [{ id: 1, name: 'M', price: 20000 }] },
      { id: 2, name: 'Latte', status: 'ACTIVE', availableForSale: true, variants: [{ id: 2, name: 'M', price: 30000 }] },
    ], page: 0, size: 50, total: 2 })),
    http.post('*/api/pos/orders', () => HttpResponse.json({ code: 'PRODUCT_OUTSIDE_SALE_WINDOW', message: 'Latte không bán ngoài khung giờ đã đặt', fields: {} }, { status: 409 })),
  );
  render(<Providers><MemoryRouter><PosMainPage /></MemoryRouter></Providers>);
  const user = userEvent.setup();
  const outside = await screen.findByRole('button', { name: /Trà.*Ngoài giờ/ });
  expect((outside as HTMLButtonElement).disabled).toBe(true);
  await user.click(screen.getByRole('button', { name: 'Mang đi' }));
  await user.click(screen.getByRole('button', { name: /Latte/ }));
  await user.click(screen.getByRole('button', { name: 'Thu tiền' }));
  expect((await screen.findByRole('alert')).textContent).toContain('Latte không bán ngoài khung giờ đã đặt');
});
