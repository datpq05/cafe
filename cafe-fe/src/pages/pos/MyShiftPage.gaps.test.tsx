import { expect, it } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { MyShiftPage } from './MyShiftPage';

it('đổi mật khẩu và đặt PIN theo DTO, hiển thị lỗi máy chủ', async () => {
  let password: unknown;
  let pin: unknown;
  server.use(
    http.get('*/api/me/attendances', () => HttpResponse.json([])),
    http.get('*/api/me/schedule', () => HttpResponse.json([])),
    http.get('*/api/me/payslips', () => HttpResponse.json([])),
    http.put('*/api/me/password', async ({ request }) => {
      password = await request.json();
      return HttpResponse.json({ code: 'INVALID', message: 'Mật khẩu cũ không đúng' }, { status: 400 });
    }),
    http.put('*/api/me/pin', async ({ request }) => {
      pin = await request.json();
      return new HttpResponse(null, { status: 200 });
    }),
  );
  render(<Providers><MyShiftPage /></Providers>);
  const user = userEvent.setup();
  await user.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }));
  await user.type(screen.getByLabelText('Mật khẩu hiện tại'), 'oldpassword');
  await user.type(screen.getByLabelText('Mật khẩu mới'), 'newpassword');
  await user.click(screen.getByRole('button', { name: 'Lưu mật khẩu' }));
  expect((await screen.findByRole('alert')).textContent).toContain('Mật khẩu cũ không đúng');
  expect(password).toEqual({ currentPassword: 'oldpassword', newPassword: 'newpassword' });
  await user.click(screen.getByRole('button', { name: /đóng/i }));
  await user.click(screen.getByRole('button', { name: 'Đặt PIN' }));
  await user.type(screen.getByLabelText('PIN mới'), '1234');
  await user.click(screen.getByRole('button', { name: 'Lưu PIN' }));
  await waitFor(() => expect(pin).toEqual({ pin: '1234' }));
  expect(await screen.findByText('Đã cập nhật thông tin bảo mật.')).toBeTruthy();
});
