import { afterEach, expect, it } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { AdminAttendancePage, AdminEmployeesPage, AdminPayrollPage, AdminShiftsPage } from './AdminHrPages';
import { useSession } from '../../stores/session';

afterEach(() => useSession.getState().logout());

function payrollPermission() {
  useSession.getState().start({ accessToken: 'test', expiresAt: '2099-01-01T00:00:00Z', employee: { id: 1, code: 'AD', fullName: 'Chủ quán', position: 'Chủ quán', permissions: ['USER_MANAGE', 'PAYROLL_FINALIZE'] } });
}
const employee = { id: 3, code: 'NV3', fullName: 'An', phone: null, email: null, position: 'Pha chế', employmentType: 'FULL_TIME', status: 'ACTIVE', username: 'an', hasInsurance: true, hiredOn: '2026-01-01', roles: [{ id: 2, code: 'BAR', name: 'Pha chế' }] };

it('tạo kỳ lương gửi ngày đầu tháng và hiển thị lỗi máy chủ', async () => {
  payrollPermission();
  let body: unknown;
  server.use(
    http.get('*/api/admin/payrolls', () => HttpResponse.json([])),
    http.post('*/api/admin/payrolls', async ({ request }) => {
      body = await request.json();
      return HttpResponse.json({ code: 'INVALID_INPUT', message: 'Kỳ lương đã tồn tại' }, { status: 400 });
    }),
  );
  render(<Providers><AdminPayrollPage /></Providers>);
  const user = userEvent.setup();
  await user.clear(screen.getByLabelText('Tháng'));
  await user.type(screen.getByLabelText('Tháng'), '2026-11');
  await user.click(screen.getByRole('button', { name: 'Tạo kỳ lương' }));
  expect((await screen.findByRole('alert')).textContent).toContain('Kỳ lương đã tồn tại');
  expect(body).toEqual({ periodMonth: '2026-11-01' });
});

it('hiển thị lỗi thiếu cấu hình bảo hiểm khi tính lương', async () => {
  payrollPermission();
  server.use(
    http.get('*/api/admin/payrolls', () => HttpResponse.json([{ id: 1, periodMonth: '2026-12-01', status: 'DRAFT', totalNetPay: 0 }])),
    http.get('*/api/admin/payrolls/1', () => HttpResponse.json({ period: { id: 1, periodMonth: '2026-12-01', status: 'DRAFT', totalNetPay: 0 }, pendingAttendances: [], payslips: [] })),
    http.post('*/api/admin/payrolls/1/calculate', () => HttpResponse.json({
      code: 'SETTING_MISSING', message: 'Chưa cấu hình tỷ lệ bảo hiểm trong cài đặt (payroll.insurance_*_percent)',
    }, { status: 409 })),
  );
  render(<Providers><AdminPayrollPage /></Providers>);
  await userEvent.click(await screen.findByRole('button', { name: 'Tính lương' }));
  expect((await screen.findByRole('alert')).textContent).toContain('Chưa cấu hình tỷ lệ bảo hiểm');
});

it('chép tuần và xác nhận từ chối đơn nghỉ, cập nhật danh sách', async () => {
  let rejected = false;
  let copiedWeek = '';
  server.use(
    http.get('*/api/admin/employees', () => HttpResponse.json([])),
    http.get('*/api/admin/shift-templates', () => HttpResponse.json([])),
    http.get('*/api/admin/schedule', () => HttpResponse.json({ assignments: [] })),
    http.get('*/api/admin/swaps', () => HttpResponse.json([])),
    http.get('*/api/admin/leaves', () => HttpResponse.json(rejected ? [] : [{
      id: 1, employeeName: 'An', fromDate: '2026-12-01', toDate: '2026-12-02', reason: 'Có việc',
    }])),
    http.post('*/api/admin/schedule/copy-week', async ({ request }) => {
      copiedWeek = (await request.json() as { targetWeek: string }).targetWeek;
      return HttpResponse.json({ copiedCount: 2, skipped: [] });
    }),
    http.post('*/api/admin/leaves/1/reject', () => {
      rejected = true;
      return HttpResponse.json({});
    }),
  );
  render(<Providers><AdminShiftsPage /></Providers>);
  const user = userEvent.setup();
  await user.click(screen.getByRole('button', { name: 'Chép tuần trước' }));
  expect(await screen.findByText('Đã chép 2 ca.')).toBeTruthy();
  expect(copiedWeek).toBe('2026-11-30');
  await user.click(await screen.findByRole('button', { name: 'Từ chối' }));
  expect(rejected).toBe(false);
  const dialog = screen.getByRole('alertdialog');
  await user.click(within(dialog).getByRole('button', { name: 'Xác nhận' }));
  expect(await screen.findByText('Không có đơn nghỉ phép chờ duyệt')).toBeTruthy();
});

it('tạo, sửa và đặt lại mật khẩu nhân viên theo DTO thực tế', async () => {
  let created: unknown;
  let updated: unknown;
  let resets = 0;
  server.use(
    http.get('*/api/admin/employees', () => HttpResponse.json([employee])),
    http.get('*/api/admin/roles', () => HttpResponse.json([{ id: 2, name: 'Pha chế', code: 'BAR', permissions: [] }])),
    http.post('*/api/admin/employees', async ({ request }) => { created = await request.json(); return HttpResponse.json({ ...employee, temporaryPassword: 'matkhau-moi' }); }),
    http.put('*/api/admin/employees/3', async ({ request }) => { updated = await request.json(); return HttpResponse.json({ ...employee, temporaryPassword: null }); }),
    http.post('*/api/admin/employees/3/reset-password', () => { resets++; return HttpResponse.json({ employeeId: 3, temporaryPassword: 'tam-thoi', mustChangePassword: true }); }),
  );
  render(<Providers><AdminEmployeesPage /></Providers>);
  const user = userEvent.setup();
  await user.click(screen.getByRole('button', { name: 'Thêm nhân viên' }));
  let dialog = screen.getByRole('dialog');
  await user.type(within(dialog).getByLabelText('Mã nhân viên'), 'NV4');
  await user.type(within(dialog).getByLabelText('Tên đăng nhập'), 'binh');
  await user.type(within(dialog).getByLabelText('Ngày nhận việc'), '2026-12-01');
  await user.type(within(dialog).getByLabelText('Họ tên'), 'Bình');
  await user.type(within(dialog).getByLabelText('Vị trí'), 'Pha chế');
  await user.click(await within(dialog).findByLabelText('Pha chế'));
  await user.click(within(dialog).getByRole('button', { name: 'Lưu nhân viên' }));
  expect(await screen.findByText('matkhau-moi')).toBeTruthy();
  expect(created).toMatchObject({ code: 'NV4', username: 'binh', hiredOn: '2026-12-01', roleIds: [2] });
  await user.click(screen.getByRole('button', { name: 'Đã ghi nhận' }));
  await user.click(await screen.findByRole('button', { name: /^Sửa$/ }));
  dialog = screen.getByRole('dialog');
  await user.clear(within(dialog).getByLabelText('Họ tên'));
  await user.type(within(dialog).getByLabelText('Họ tên'), 'An mới');
  await user.click(within(dialog).getByRole('button', { name: 'Lưu nhân viên' }));
  await screen.findByRole('button', { name: 'Đặt lại mật khẩu' });
  expect(updated).toMatchObject({ fullName: 'An mới', hasInsurance: true, roleIds: [2] });
  await user.click(screen.getByRole('button', { name: 'Đặt lại mật khẩu' }));
  expect(resets).toBe(0);
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận' }));
  expect(await screen.findByText('tam-thoi')).toBeTruthy();
  expect(resets).toBe(1);
});

it('thêm mức lương và xác nhận phiếu tạm ứng', async () => {
  payrollPermission();
  let compensation: unknown;
  let advance: unknown;
  server.use(
    http.get('*/api/admin/employees', () => HttpResponse.json([employee])),
    http.get('*/api/admin/employees/3/compensations', () => HttpResponse.json([])),
    http.post('*/api/admin/employees/3/compensations', async ({ request }) => { compensation = await request.json(); return HttpResponse.json({}); }),
    http.post('*/api/admin/employees/3/advances', async ({ request }) => { advance = await request.json(); return HttpResponse.json({ id: 1, code: 'PC1' }); }),
  );
  render(<Providers><AdminEmployeesPage /></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Mức lương' }));
  let dialog = screen.getByRole('dialog');
  await user.type(within(dialog).getByLabelText('Hiệu lực từ'), '2026-12-01');
  await user.type(within(dialog).getByLabelText('Mức lương (đ)'), '5000000');
  await user.type(within(dialog).getByLabelText('Ngày công chuẩn'), '26');
  await user.click(within(dialog).getByRole('button', { name: 'Thêm mức lương' }));
  await waitFor(() => expect(compensation).toBeDefined());
  expect(compensation).toMatchObject({ validFrom: '2026-12-01', amount: 5000000, allowance: 0 });
  await user.click(within(dialog).getByRole('button', { name: 'Đóng' }));
  await user.click(screen.getByRole('button', { name: 'Tạm ứng' }));
  dialog = screen.getByRole('dialog');
  await user.type(within(dialog).getByLabelText('Số tiền (đ)'), '100000');
  await user.type(within(dialog).getByLabelText('Nội dung'), 'Tạm ứng tháng này');
  await user.click(within(dialog).getByRole('button', { name: 'Lập phiếu tạm ứng' }));
  expect(advance).toBeUndefined();
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận' }));
  expect(await screen.findByText('Đã lập phiếu PC1.')).toBeTruthy();
  expect(advance).toMatchObject({ amount: 100000, fund: 'BANK', note: 'Tạm ứng tháng này' });
});

it('thử lại tạm ứng sau lỗi dùng lại cùng Idempotency-Key', async () => {
  payrollPermission();
  let calls = 0;
  const keys: (string | null)[] = [];
  server.use(
    http.get('*/api/admin/employees', () => HttpResponse.json([employee])),
    http.post('*/api/admin/employees/3/advances', ({ request }) => { calls++; keys.push(request.headers.get('Idempotency-Key')); return calls === 1 ? HttpResponse.json({ code: 'NETWORK', message: 'Không thể lập phiếu' }, { status: 503 }) : HttpResponse.json({ id: 1, code: 'PC1' }); }),
  );
  render(<Providers><AdminEmployeesPage /></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Tạm ứng' }));
  const dialog = screen.getByRole('dialog');
  await user.type(within(dialog).getByLabelText('Số tiền (đ)'), '100000');
  await user.type(within(dialog).getByLabelText('Nội dung'), 'Tạm ứng');
  await user.click(within(dialog).getByRole('button', { name: 'Lập phiếu tạm ứng' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận' }));
  expect((await within(dialog).findByRole('alert')).textContent).toContain('không chi trùng');
  await user.click(within(dialog).getByRole('button', { name: 'Lập phiếu tạm ứng' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xác nhận' }));
  expect(await within(dialog).findByText('Đã lập phiếu PC1.')).toBeTruthy();
  expect(calls).toBe(2);
  expect(keys[0]).toBeTruthy();
  expect(keys[1]).toBe(keys[0]);
});

it('sửa công bắt buộc lý do và duyệt số phút tăng ca', async () => {
  let edited: unknown;
  let overtime: unknown;
  server.use(
    http.get('*/api/admin/attendances', () => HttpResponse.json([{ id: 7, employeeName: 'An', workDate: '2026-12-01', checkIn: '2026-12-01T07:00:00+07:00', checkOut: null, status: 'OPEN' }])),
    http.patch('*/api/admin/attendances/7', async ({ request }) => { edited = await request.json(); return HttpResponse.json({}); }),
    http.post('*/api/admin/attendances/7/overtime', async ({ request }) => { overtime = await request.json(); return HttpResponse.json({}); }),
  );
  render(<Providers><AdminAttendancePage /></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Sửa công / tăng ca' }));
  const dialog = screen.getByRole('dialog');
  await user.type(within(dialog).getByLabelText('Giờ ra mới'), '2026-12-01T17:00');
  await user.click(within(dialog).getByRole('button', { name: 'Lưu giờ công' }));
  expect(within(dialog).getByRole('alert').textContent).toContain('lý do');
  expect(edited).toBeUndefined();
  await user.type(within(dialog).getByLabelText('Phút tăng ca'), '60');
  await user.click(within(dialog).getByRole('button', { name: 'Duyệt tăng ca' }));
  await within(dialog).findByText('Đã cập nhật tăng ca.');
  expect(overtime).toEqual({ overtimeMinutes: 60 });
  await user.type(within(dialog).getByLabelText('Lý do sửa công'), 'Quên chấm ra');
  await user.click(within(dialog).getByRole('button', { name: 'Lưu giờ công' }));
  await waitFor(() => expect(edited).toEqual({ checkIn: null, checkOut: '2026-12-01T17:00:00+07:00', editReason: 'Quên chấm ra' }));
});

it('sửa mẫu ca giữ định mức nhân sự và xác nhận xóa', async () => {
  let updated: unknown;
  let deleted = false;
  server.use(
    http.get('*/api/admin/employees', () => HttpResponse.json([])),
    http.get('*/api/admin/schedule', () => HttpResponse.json({ assignments: [] })),
    http.get('*/api/admin/swaps', () => HttpResponse.json([])),
    http.get('*/api/admin/leaves', () => HttpResponse.json([])),
    http.get('*/api/admin/shift-templates', () => HttpResponse.json([{ id: 1, code: 'S', name: 'Sáng', startTime: '07:00', endTime: '12:00', minStaff: { BARISTA: 2 } }])),
    http.put('*/api/admin/shift-templates/1', async ({ request }) => { updated = await request.json(); return HttpResponse.json({}); }),
    http.delete('*/api/admin/shift-templates/1', () => { deleted = true; return new HttpResponse(null, { status: 204 }); }),
  );
  render(<Providers><AdminShiftsPage /></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Sửa mẫu ca S' }));
  const dialog = screen.getByRole('dialog');
  await user.clear(within(dialog).getByLabelText('Tên ca'));
  await user.type(within(dialog).getByLabelText('Tên ca'), 'Ca sáng');
  await user.click(within(dialog).getByRole('button', { name: 'Lưu mẫu ca' }));
  await waitFor(() => expect(updated).toMatchObject({ name: 'Ca sáng', minStaff: { BARISTA: 2 } }));
  await user.click(await screen.findByRole('button', { name: 'Xóa mẫu ca S' }));
  expect(deleted).toBe(false);
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Xóa' }));
  await waitFor(() => expect(deleted).toBe(true));
});

it('chỉ sửa thưởng và thuế phiếu lương nháp, hiện lỗi máy chủ', async () => {
  payrollPermission();
  let body: unknown;
  server.use(
    http.get('*/api/admin/payrolls', () => HttpResponse.json([{ id: 1, periodMonth: '2026-12-01', status: 'DRAFT', totalNetPay: 100000 }])),
    http.get('*/api/admin/payrolls/1', () => HttpResponse.json({ period: { id: 1, periodMonth: '2026-12-01', status: 'DRAFT', totalNetPay: 100000 }, pendingAttendances: [], payslips: [{ id: 7, employeeName: 'An', employeeCode: 'NV3', workedDays: 1, netPay: 100000, bonus: 0, incomeTax: 0 }] })),
    http.patch('*/api/admin/payslips/7', async ({ request }) => { body = await request.json(); return HttpResponse.json({ code: 'LOCKED', message: 'Phiếu đã chốt' }, { status: 409 }); }),
  );
  render(<Providers><AdminPayrollPage /></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Sửa phiếu lương' }));
  const dialog = screen.getByRole('dialog');
  await user.clear(within(dialog).getByLabelText('Thưởng (đ)'));
  await user.type(within(dialog).getByLabelText('Thưởng (đ)'), '120000');
  await user.click(within(dialog).getByRole('button', { name: 'Lưu phiếu lương' }));
  expect(await within(dialog).findByRole('alert')).toHaveProperty('textContent', 'Phiếu đã chốt');
  expect(body).toEqual({ bonus: 120000, incomeTax: 0 });
});
