import { expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { PosPayPage } from './PosPayPage';

it('khóa thu tiền khi hóa đơn chưa có số còn phải thu từ máy chủ', async () => {
  server.use(
    http.get('*/api/pos/orders/1', () => HttpResponse.json({ id: 1, code: 'A1', status: 'CONFIRMED', paymentStatus: 'UNPAID', subtotal: 50000, discountAmount: 0, total: 50000, items: [], payments: [] })),
    http.get('*/api/pos/orders/1/invoice', () => HttpResponse.json({ netPaidTotal: 10000 })),
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json({ id: 1 })),
    http.get('*/api/public/payment-gateways', () => HttpResponse.json([])),
  );
  render(<Providers><MemoryRouter initialEntries={['/pos/pay/1']}><Routes><Route path="/pos/pay/:id" element={<PosPayPage />} /></Routes></MemoryRouter></Providers>);
  expect(await screen.findByText(/Máy chủ chưa cung cấp số tiền còn phải thu/)).toBeTruthy();
  await userEvent.setup().click(screen.getByRole('button', { name: 'Tiếp tục thanh toán' }));
  expect((screen.getByRole('button', { name: /Xác nhận thu/ }) as HTMLButtonElement).disabled).toBe(true);
});

it('dùng số còn phải thu do máy chủ trả, kể cả khi khác tổng trừ khoản thanh toán', async () => {
  server.use(
    http.get('*/api/pos/orders/2', () => HttpResponse.json({ id: 2, code: 'A2', status: 'CONFIRMED', paymentStatus: 'UNPAID', subtotal: 50000, discountAmount: 0, total: 50000, items: [], payments: [{ status: 'PAID', amount: 10000 }] })),
    http.get('*/api/pos/orders/2/invoice', () => HttpResponse.json({ netPaidTotal: 5000, remainingAmount: 45000 })),
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json({ id: 1 })),
    http.get('*/api/public/payment-gateways', () => HttpResponse.json([])),
  );
  render(<Providers><MemoryRouter initialEntries={['/pos/pay/2']}><Routes><Route path="/pos/pay/:id" element={<PosPayPage />} /></Routes></MemoryRouter></Providers>);
  await userEvent.setup().click(await screen.findByRole('button', { name: 'Tiếp tục thanh toán' }));
  expect(await screen.findByRole('button', { name: /Xác nhận thu 45\.000/ })).toBeTruthy();
  await userEvent.setup().type(screen.getByLabelText('Tiền khách đưa'), '50000');
  expect(screen.getAllByText(/5\.000/).length).toBeGreaterThan(0);
});

it('không thu tiền mặt khi còn giao dịch đang chờ', async () => {
  server.use(
    http.get('*/api/pos/orders/3', () => HttpResponse.json({ id: 3, code: 'A3', status: 'PENDING', paymentStatus: 'PENDING', subtotal: 50000, discountAmount: 0, total: 50000, items: [], payments: [] })),
    http.get('*/api/pos/orders/3/invoice', () => HttpResponse.json({ netPaidTotal: 0, remainingAmount: 50000, payments: [{ id: 5, status: 'PENDING', amount: 50000 }] })),
    http.get('*/api/pos/cash-shifts/current', () => HttpResponse.json({ id: 1 })),
    http.get('*/api/public/payment-gateways', () => HttpResponse.json([])),
  );
  render(<Providers><MemoryRouter initialEntries={['/pos/pay/3']}><Routes><Route path="/pos/pay/:id" element={<PosPayPage />} /></Routes></MemoryRouter></Providers>);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Tiếp tục thanh toán' }));
  await user.type(screen.getByLabelText('Tiền khách đưa'), '50000');
  expect(screen.getByText(/Đơn có giao dịch đang chờ/)).toBeTruthy();
  expect((screen.getByRole('button', { name: /Xác nhận thu/ }) as HTMLButtonElement).disabled).toBe(true);
});
