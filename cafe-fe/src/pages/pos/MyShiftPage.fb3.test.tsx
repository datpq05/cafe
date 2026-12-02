import { expect, it } from 'vitest';
import { render, screen, within } from '@testing-library/react';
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

it('hiển thị cờ thao tác và xác nhận từ chối rồi tải lại danh sách', async () => {
  let declined = false;
  server.use(
    http.get('*/api/me/attendances', () => HttpResponse.json([])),
    http.get('*/api/me/schedule', () => HttpResponse.json([])),
    http.get('*/api/me/payslips', () => HttpResponse.json([])),
    http.get('*/api/me/advance-requests', () => HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })),
    http.get('*/api/me/swaps', () => HttpResponse.json(declined ? [] : [{ id: 5, assignmentId: 2, workDate: '2026-12-02', templateCode: 'S', startsAt: '2026-12-02T00:00:00Z', endsAt: '2026-12-02T08:00:00Z', requestedBy: 1, requestedByName: 'An', swapWith: 2, swapWithName: 'Bình', status: 'REQUESTED', decidedBy: null, createdAt: '2026-12-01T00:00:00Z', canAccept: true, canDecline: true, canCancel: false }])),
    http.post('*/api/me/swaps/5/decline', () => { declined = true; return HttpResponse.json({}); }),
  );
  render(<Providers><MyShiftPage /></Providers>);
  const user = userEvent.setup();
  expect(await screen.findByText('An → Bình')).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Đồng ý' })).toBeTruthy();
  expect(screen.queryByRole('button', { name: 'Hủy yêu cầu' })).toBeNull();
  await user.click(screen.getByRole('button', { name: 'Từ chối' }));
  expect(declined).toBe(false);
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận' }));
  expect(await screen.findByText('Chưa có yêu cầu đổi ca')).toBeTruthy();
});
