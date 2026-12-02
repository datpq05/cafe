import { expect, it } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { MyShiftPage } from './MyShiftPage';
import { useSession } from '../../stores/session';
import { afterEach, beforeEach } from 'vitest';

// Dữ liệu riêng tư gắn với chủ phiên, nên test phải đăng nhập như một nhân viên.
const staffSession = {
  accessToken: 'test-token', expiresAt: '2099-01-01T00:00:00Z',
  employee: { id: 1, code: 'NV1', fullName: 'Nhân viên', position: 'Phục vụ', permissions: [] as string[] },
};
beforeEach(() => useSession.getState().start(staffSession));
afterEach(() => useSession.getState().logout());

it('gửi yêu cầu tạm ứng và tải lại danh sách của nhân viên', async () => {
  let body: unknown;
  let sent = false;
  server.use(
    http.get('*/api/me/attendances', () => HttpResponse.json([])),
    http.get('*/api/me/schedule', () => HttpResponse.json([])),
    http.get('*/api/me/payslips', () => HttpResponse.json([])),
    http.get('*/api/me/advance-requests', () => HttpResponse.json({ items: sent ? [{ id: 1, employeeId: 1, amount: 500000, reason: 'Chi phí', status: 'PENDING', createdAt: '2026-12-02T10:00:00+07:00' }] : [], page: 0, size: 20, total: sent ? 1 : 0 })),
    http.post('*/api/me/advance-requests', async ({ request }) => { body = await request.json(); sent = true; return HttpResponse.json({}, { status: 201 }); }),
  );
  render(<Providers><MyShiftPage /></Providers>);
  const user = userEvent.setup();
  await user.click(screen.getByRole('button', { name: 'Xin tạm ứng' }));
  await user.type(screen.getByLabelText('Số tiền tạm ứng'), '500000');
  await user.type(screen.getByLabelText('Lý do'), 'Chi phí');
  await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu' }));
  await waitFor(() => expect(body).toEqual({ amount: 500000, reason: 'Chi phí' }));
  expect(await screen.findByText(/Chờ duyệt/)).toBeTruthy();
});
