import { afterEach, expect, it } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { useSession } from '../../stores/session';
import { server } from '../../test/msw';
import { MyShiftPage } from './MyShiftPage';

afterEach(() => useSession.getState().logout());

it('không hiện tạm ứng nhân viên A khi nhân viên B đang tải', async () => {
  let finish!: () => void;
  const wait = new Promise<void>(resolve => { finish = resolve; });
  server.use(
    http.get('*/api/me/attendances', () => HttpResponse.json([])),
    http.get('*/api/me/schedule', () => HttpResponse.json([])),
    http.get('*/api/me/payslips', () => HttpResponse.json([])),
    http.get('*/api/me/swaps', () => HttpResponse.json([])),
    http.get('*/api/me/advance-requests', async ({ request }) => {
      if (request.headers.get('Authorization') === 'Bearer B') { await wait; return HttpResponse.json({ items: [], size: 20, total: 0 }); }
      return HttpResponse.json({ items: [{ id: 1, amount: 150000, status: 'PENDING', reason: 'RIÊNG CỦA A', createdAt: '2026-12-02T01:00:00Z' }], size: 20, total: 1 });
    }),
  );
  const login = (id: number, accessToken: string) => useSession.getState().start({ accessToken, expiresAt: '2099-01-01T00:00:00Z', employee: { id, code: 'NV', fullName: 'NV', position: 'NV', permissions: [] } });
  login(1, 'A');
  render(<Providers><MyShiftPage /></Providers>);
  expect(await screen.findByText(/RIÊNG CỦA A/)).toBeTruthy();
  act(() => { useSession.getState().logout(); login(2, 'B'); });
  expect(screen.queryByText(/RIÊNG CỦA A/)).toBeNull();
  await act(async () => finish());
  expect(screen.queryByText(/RIÊNG CỦA A/)).toBeNull();
});
