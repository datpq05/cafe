import { afterEach, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { AppRoutes } from '../../app/router';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';

const staffSession = {
  accessToken: 'staff-tok',
  expiresAt: '2099-01-01T00:00:00Z',
  employee: {
    id: 5,
    code: 'NV5',
    fullName: 'Nhân viên B',
    position: 'Phục vụ',
    permissions: ['ORDER_CREATE'],
  },
};

afterEach(() => {
  useSession.getState().logout();
});

it('/me hiển thị chấm công, lịch ca và xác nhận phiếu lương đã chốt', async () => {
  let confirmedAt: string | null = null;
  server.use(
    http.get('*/api/me/attendances', () =>
      HttpResponse.json([
        { id: 1, workDate: '2026-12-02', checkIn: '2026-12-02T07:00:00+07:00', checkOut: null, workedMinutes: null, overtimeMinutes: 0, missingMinutes: 0, outsideShift: false, status: 'OPEN' },
      ]),
    ),
    http.get('*/api/me/schedule', () =>
      HttpResponse.json([
        { id: 10, employeeId: 5, employeeCode: 'NV5', employeeName: 'Nhân viên B', templateId: 1, templateCode: 'S', templateName: 'Ca Sáng', workDate: '2026-12-02', startsAt: '2026-12-02T07:00:00+07:00', endsAt: '2026-12-02T15:00:00+07:00', status: 'PUBLISHED' },
      ]),
    ),
    http.get('*/api/me/payslips', () =>
      HttpResponse.json([
        { id: 20, periodId: 1, periodMonth: '2026-11-01', periodStatus: 'FINALIZED', workedDays: '26', workedHours: '208', basePay: 8000000, overtimePay: 0, allowance: 500000, bonus: 0, shortTime: 0, insurance: 0, incomeTax: 0, advance: 0, grossPay: 8500000, netPay: 8500000, confirmedAt },
      ]),
    ),
    http.post('*/api/me/payslips/20/confirm', () => {
      confirmedAt = '2026-12-02T08:15:00Z';
      return HttpResponse.json({
        id: 20, periodId: 1, periodMonth: '2026-11-01', periodStatus: 'FINALIZED', workedDays: '26', workedHours: '208',
        basePay: 8000000, overtimePay: 0, allowance: 500000, bonus: 0, shortTime: 0, insurance: 0, incomeTax: 0, advance: 0, grossPay: 8500000, netPay: 8500000, confirmedAt,
      });
    }),
  );

  useSession.getState().start(staffSession);
  render(
    <Providers>
      <MemoryRouter initialEntries={['/me']}>
        <AppRoutes />
      </MemoryRouter>
    </Providers>,
  );

  const user = userEvent.setup();
  expect(await screen.findByText(/Ngày 2026-12-02/)).toBeTruthy();

  await user.click(screen.getByRole('tab', { name: 'Lịch ca' }));
  expect(await screen.findByText(/Ca Sáng/)).toBeTruthy();

  await user.click(screen.getByRole('tab', { name: 'Phiếu lương' }));
  await user.click(await screen.findByRole('button', { name: 'Xác nhận phiếu lương' }));
  expect(await screen.findByText('Đã xác nhận')).toBeTruthy();
});
