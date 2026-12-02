import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';
import { AdminEmployeesPage } from './AdminHrPages';

afterEach(() => { useSession.getState().logout(); sessionStorage.removeItem('artisan.pendingWrites'); });

it('giữ khóa tạm ứng sau khi mất phản hồi và mở lại hộp thoại', async () => {
  const keys: string[] = [];
  server.use(
    http.get('*/api/admin/employees', () => HttpResponse.json([{ id: 3, code: 'NV3', fullName: 'An', position: 'Pha chế', status: 'ACTIVE', roles: [] }])),
    http.post('*/api/admin/employees/3/advances', ({ request }) => {
      keys.push(request.headers.get('Idempotency-Key') ?? '');
      return keys.length === 1 ? HttpResponse.error() : HttpResponse.json({ id: 1, code: 'PC1' });
    }),
  );
  useSession.getState().start({ accessToken: 'test', expiresAt: '2099-01-01T00:00:00Z', employee: { id: 1, code: 'AD', fullName: 'Chủ quán', position: 'Chủ quán', permissions: ['PAYROLL_FINALIZE'] } });
  render(<Providers><AdminEmployeesPage /></Providers>);
  const user = userEvent.setup();
  async function send() {
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText('Số tiền (đ)'), '150000');
    await user.type(within(dialog).getByLabelText('Nội dung'), 'Ứng lương');
    await user.click(within(dialog).getByRole('button', { name: 'Lập phiếu tạm ứng' }));
    await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận' }));
  }
  await user.click(await screen.findByRole('button', { name: 'Tạm ứng' }));
  await send();
  await screen.findByRole('alert');
  await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Đóng' }));
  await user.click(screen.getByRole('button', { name: 'Tạm ứng' }));
  expect(screen.getByText(/đang chờ đối soát/)).toBeTruthy();
  await send();
  await waitFor(() => expect(keys).toHaveLength(2));
  expect(keys[0]).toBeTruthy();
  expect(keys[1]).toBe(keys[0]);
  expect(await screen.findByText('Đã lập phiếu PC1.')).toBeTruthy();
});
