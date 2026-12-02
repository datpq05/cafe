import { expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { QueueBoardPage } from './QueueBoardPage';

it('hiện tên món của số đang mời', async () => {
  server.use(http.get('*/api/public/queue', () => HttpResponse.json({ serving: [21], preparing: [], servingDetails: [{ queueNumber: 21, itemNames: ['Latte', 'Croissant'] }] })));
  render(<Providers><QueueBoardPage /></Providers>);
  expect(await screen.findByText('Latte · Croissant')).toBeTruthy();
});
