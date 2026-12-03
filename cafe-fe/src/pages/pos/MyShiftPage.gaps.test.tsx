import { expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { MyShiftPage } from './MyShiftPage';

it('đổi mật khẩu theo DTO, hiển thị lỗi máy chủ và không có mục đặt PIN', async () => {
  let password: unknown;
  server.use(
    http.get('*/api/me/attendances', () => HttpResponse.json([])),
    http.get('*/api/me/schedule', () => HttpResponse.json([])),
    http.get('*/api/me/payslips', () => HttpResponse.json([])),
    http.put('*/api/me/password', async ({ request }) => {
      password = await request.json();
      return HttpResponse.json({ code: 'INVALID', message: 'Mật khẩu cũ không đúng' }, { status: 400 });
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
  expect(screen.queryByRole('button', { name: 'Đặt PIN' })).toBeNull();
});
