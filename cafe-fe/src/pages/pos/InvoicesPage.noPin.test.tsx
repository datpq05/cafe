import { afterEach, expect, it } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/msw';
import { InvoicesPage } from './InvoicesPage';
import { useSession } from '../../stores/session';

afterEach(() => useSession.getState().logout());

it('hoàn tiền không PIN, khóa gửi đúp và hiển thị lỗi thiếu quyền', async () => {
  const invoice = {
    orderId: 5, orderCode: 'A005', createdAt: '2026-12-02T01:00:00Z',
    total: 50000, paidTotal: 50000, refundedTotal: 0, paymentStatus: 'PAID',
    items: [], payments: [{ id: 12, status: 'PAID', method: 'CASH', amount: 40000, refunds: [{ id: 1, amount: 10000 }] }, { id: 13, status: 'PAID', method: 'CASH', amount: 10000, refunds: null }],
  };
  const calls: unknown[] = [];
  let release!: () => void;
  const pending = new Promise<void>(resolve => { release = resolve; });
  server.use(
    http.get('*/api/pos/invoices', () => HttpResponse.json({ items: [invoice], total: 1 })),
    http.get('*/api/pos/orders/5/invoice', () => HttpResponse.json(invoice)),
    http.post('*/api/pos/payments/12/refunds', async ({ request }) => {
      calls.push(await request.json());
      await pending;
      return HttpResponse.json({ code: 'PERMISSION_DENIED', message: 'Bạn không có quyền hoàn tiền' }, { status: 403 });
    }),
  );
  useSession.getState().start({ accessToken: 'test', expiresAt: '2099-01-01T00:00:00Z', employee: { id: 1, code: 'QL', fullName: 'Quản lý', position: 'Quản lý', permissions: ['ORDER_PAYMENT', 'ORDER_REFUND'] } });
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><InvoicesPage /></QueryClientProvider>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Chi tiết & In' }));
  await user.click(await screen.findByRole('button', { name: 'Hoàn tiền' }));
  await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Tiếp tục' }));
  expect((within(screen.getByLabelText('Giao dịch thanh toán')).getByRole('option', { name: /#13/ }) as HTMLOptionElement).disabled).toBe(true);
  await user.selectOptions(screen.getByLabelText('Giao dịch thanh toán'), '12');
  await user.type(screen.getByLabelText('Lý do hoàn tiền'), 'Khách yêu cầu');
  await user.type(screen.getByLabelText('Số tiền hoàn'), 'x');
  expect((screen.getByRole('button', { name: 'Xác nhận hoàn tiền' }) as HTMLButtonElement).disabled).toBe(true);
  await user.click(screen.getByRole('button', { name: 'Xác nhận hoàn tiền' }));
  expect(calls).toHaveLength(0);
  await user.clear(screen.getByLabelText('Số tiền hoàn'));
  await user.type(screen.getByLabelText('Số tiền hoàn'), '30000');
  const submit = screen.getByRole('button', { name: 'Xác nhận hoàn tiền' });
  fireEvent.click(submit);
  fireEvent.click(submit);
  await waitFor(() => expect(calls).toEqual([{ amount: 30000, reason: 'Khách yêu cầu', method: 'CASH' }]));
  expect((screen.getByRole('button', { name: 'Đang xử lý...' }) as HTMLButtonElement).disabled).toBe(true);
  expect(screen.queryByLabelText('Mã PIN')).toBeNull();
  release();
  expect(await screen.findByText('Bạn không có quyền hoàn tiền')).toBeTruthy();
});

it('không hiện hoàn tiền nếu thiếu quyền hoàn trực tiếp', async () => {
  const invoice = { orderId: 5, orderCode: 'A005', createdAt: '2026-12-02T01:00:00Z', total: 50000, paidTotal: 50000, refundedTotal: 0, paymentStatus: 'PAID', items: [], payments: [] };
  server.use(
    http.get('*/api/pos/invoices', () => HttpResponse.json({ items: [invoice], total: 1 })),
    http.get('*/api/pos/orders/5/invoice', () => HttpResponse.json(invoice)),
  );
  useSession.getState().start({ accessToken: 'test', expiresAt: '2099-01-01T00:00:00Z', employee: { id: 1, code: 'TN', fullName: 'Thu ngân', position: 'Thu ngân', permissions: ['ORDER_PAYMENT'] } });
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><InvoicesPage /></QueryClientProvider>);
  await userEvent.setup().click(await screen.findByRole('button', { name: 'Chi tiết & In' }));
  expect(await screen.findByRole('dialog', { name: 'Hóa đơn A005' })).toBeTruthy();
  expect(screen.queryByRole('button', { name: 'Hoàn tiền' })).toBeNull();
});
