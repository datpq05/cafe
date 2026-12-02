import { expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { TablesPage } from './TablesPage';

it('hiển thị trạng thái bàn bằng tiếng Việt', async () => {
  server.use(
    http.get('*/api/pos/tables', () => HttpResponse.json([
      { id: 1, code: '01', area: 'Trong nhà', seats: 2, state: 'AVAILABLE', orderCount: 0, openTotal: 0, orders: [] },
      { id: 2, code: '02', area: 'Trong nhà', seats: 2, state: 'OCCUPIED', orderCount: 0, openTotal: 0, orders: [] },
    ])),
    http.get('*/api/pos/reservations', () => HttpResponse.json([])),
  );
  render(<Providers><MemoryRouter><TablesPage /></MemoryRouter></Providers>);
  expect(await screen.findByText('Trống')).toBeTruthy();
  expect(screen.getByText('Có khách')).toBeTruthy();
  expect(screen.queryByText(/AVAILABLE|OCCUPIED/)).toBeNull();
});
