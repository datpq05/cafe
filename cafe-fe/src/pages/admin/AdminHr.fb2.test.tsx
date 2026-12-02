import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';
import { AdminPayrollPage } from './AdminHrPages';

afterEach(() => useSession.getState().logout());

it('duyệt tạm ứng giữ cùng khóa khi thử lại sau lỗi mạng', async () => {
  useSession.getState().start({ accessToken: 'test', expiresAt: '2099-01-01T00:00:00Z', employee: { id: 1, code: 'AD', fullName: 'Chủ quán', position: 'Chủ quán', permissions: ['PAYROLL_FINALIZE'] } });
  const keys: (string | null)[] = [];
  let approved = false;
  server.use(
    http.get('*/api/admin/payrolls', () => HttpResponse.json([])),
    http.get('*/api/admin/advance-requests', () => HttpResponse.json({ items: approved ? [] : [{ id: 7, employeeId: 3, amount: 500000, reason: 'Chi phí', status: 'PENDING', createdAt: '2026-12-02T10:00:00+07:00' }], page: 0, size: 20, total: approved ? 0 : 1 })),
    http.post('*/api/admin/advance-requests/7/approve', async ({ request }) => {
      keys.push(request.headers.get('Idempotency-Key'));
      expect(await request.json()).toEqual({ fund: 'BANK' });
      if (keys.length === 1) return HttpResponse.error();
      approved = true;
      return HttpResponse.json({ id: 7, status: 'APPROVED' });
    }),
  );
  render(<Providers><AdminPayrollPage /></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Duyệt' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận duyệt' }));
  await screen.findByRole('alert');
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận duyệt' }));
  await waitFor(() => expect(keys).toHaveLength(2));
  expect(keys[0]).toMatch(/^[0-9a-f-]{36}$/i);
  expect(keys[1]).toBe(keys[0]);
  expect(await screen.findByText('Chưa có yêu cầu tạm ứng')).toBeTruthy();
});
