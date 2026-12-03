import { expect, it } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/msw';
import { AdminRolesPage } from './AdminHrPages';

it('khóa cả vai trò khi cập nhật quyền và hiển thị lỗi máy chủ', async () => {
  let release!: () => void;
  const pending = new Promise<void>(resolve => { release = resolve; });
  const calls: unknown[] = [];
  server.use(
    http.get('*/api/admin/roles', () => HttpResponse.json([{ id: 2, name: 'Pha chế', code: 'BAR', permissions: [] }])),
    http.get('*/api/admin/permissions', () => HttpResponse.json([{ code: 'ORDER_CREATE' }, { code: 'ORDER_CANCEL' }])),
    http.put('*/api/admin/roles/2', async ({ request }) => {
      calls.push(await request.json());
      await pending;
      return HttpResponse.json({ code: 'PERMISSION_DENIED', message: 'Không được cập nhật quyền' }, { status: 403 });
    }),
  );
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><AdminRolesPage /></QueryClientProvider>);
  const first = await screen.findByLabelText('BAR-ORDER_CREATE') as HTMLSelectElement;
  const second = screen.getByLabelText('BAR-ORDER_CANCEL') as HTMLSelectElement;
  fireEvent.change(first, { target: { value: 'GRANTED' } });
  fireEvent.change(second, { target: { value: 'GRANTED' } });
  await waitFor(() => expect(calls).toHaveLength(1));
  expect(second.disabled).toBe(true);
  expect(calls[0]).toEqual({ name: 'Pha chế', permissions: [{ permissionCode: 'ORDER_CREATE', requiresPin: false }] });
  release();
  expect((await screen.findByRole('alert')).textContent).toContain('Không được cập nhật quyền');
  await waitFor(() => expect(second.disabled).toBe(false));
});
