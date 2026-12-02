import { afterEach, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { Providers } from '../../app/providers';
import { server } from '../../test/msw';
import { useSession } from '../../stores/session';
import { AdminDashboardPage } from './AdminDashboardPage';
import { AdminRecipesPage } from './AdminCatalogPages';

afterEach(() => useSession.getState().logout());

it('đổi kỳ dashboard và hiển thị số liệu máy chủ', async () => {
  useSession.getState().start({ accessToken: 'token', expiresAt: '2099-01-01T00:00:00Z', employee: { id: 1, code: 'AD', fullName: 'Chủ', position: 'Chủ', permissions: ['REPORT_VIEW'] } });
  const periods: string[] = [];
  server.use(http.get('*/api/admin/dashboard', ({ request }) => {
    periods.push(new URL(request.url).searchParams.get('period') ?? '');
    return HttpResponse.json({ revenue: 100000, revenueChangePercent: -10, orderCount: 2, dineInOrders: 1, takeawayOrders: 1, averageOrderValue: 50000, cancelledOrders: 1, cancelledOrderValue: 20000, paymentRevenue: [{ method: 'CASH', provider: null, revenue: 100000 }], hourlyOrders: [], topProducts: [], pendingTasks: { leaveRequests: 0, swapRequests: 0, unapprovedCashShifts: 0, lowOrNegativeStock: 0, expiringStock: 0 } });
  }));
  render(<Providers><MemoryRouter><AdminDashboardPage /></MemoryRouter></Providers>);
  expect(await screen.findByText('Giảm 10% so với kỳ trước')).toBeTruthy();
  expect(screen.getByText('Tiền mặt')).toBeTruthy();
  await userEvent.click(screen.getByRole('button', { name: 'Tuần' }));
  await screen.findByText('Giảm 10% so với kỳ trước');
  expect(periods).toEqual(['TODAY', 'WEEK']);
});

it('hiển thị giá vốn công thức theo từng kênh', async () => {
  server.use(http.get('*/api/admin/variants/1/recipe', () => HttpResponse.json({
    variantId: 1, productId: 2, productName: 'Latte', variantName: 'M', price: 55000,
    dineInCost: 4500, takeawayCost: 6300, dineInCostPercent: 8.2, takeawayCostPercent: 11.5,
    dineInGrossProfit: 50500, takeawayGrossProfit: 48700,
    items: [{ id: 1, ingredientId: 1, ingredientCode: 'CF', ingredientName: 'Cà phê', unit: 'g', quantity: 18, appliesTo: 'ALL', lastUnitCost: 250, lineCost: 4500 }],
  })));
  render(<Providers><MemoryRouter><AdminRecipesPage /></MemoryRouter></Providers>);
  expect(await screen.findByText('Cà phê')).toBeTruthy();
  expect(screen.getByText(/8.2%/)).toBeTruthy();
  expect(screen.getByText(/48.700/)).toBeTruthy();
});
