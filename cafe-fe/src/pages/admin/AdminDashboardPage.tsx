import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { BarChart } from '../../components/admin/BarChart';
import { Card, ErrorState, Skeleton } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import { formatVnd } from '../../utils/money';

export function AdminDashboardPage() {
  const query = useQuery({
    queryKey: ['admin-dashboard'],
    queryFn: ({ signal }) => adminService.dashboard(signal),
  });

  if (query.isPending) {
    return (
      <main className="mx-auto max-w-6xl p-4">
        <h1 className="mb-4 font-serif text-2xl font-bold">Tổng quan</h1>
        <Skeleton title="Đang tải tổng quan trong ngày" />
      </main>
    );
  }

  if (query.isError) {
    return (
      <main className="mx-auto max-w-6xl p-4">
        <h1 className="mb-4 font-serif text-2xl font-bold">Tổng quan</h1>
        <ErrorState description={query.error.message} onRetry={() => void query.refetch()} />
      </main>
    );
  }

  const d = query.data;
  const tasks = [
    { label: 'Đơn nghỉ phép chờ duyệt', count: d.pendingTasks.leaveRequests, to: '/admin/shifts' },
    { label: 'Yêu cầu đổi ca chờ duyệt', count: d.pendingTasks.swapRequests, to: '/admin/shifts' },
    { label: 'Ca két chờ duyệt', count: d.pendingTasks.unapprovedCashShifts, to: '/admin/cash-shifts' },
    { label: 'Nguyên liệu dưới mức tối thiểu', count: d.pendingTasks.lowOrNegativeStock, to: '/admin/inventory' },
    { label: 'Nguyên liệu sắp hết hạn', count: d.pendingTasks.expiringStock, to: '/admin/inventory' },
  ];

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <div className="flex items-center justify-between">
        <h1 className="font-serif text-2xl font-bold">Tổng quan hôm nay ({d.businessDate})</h1>
      </div>

      <div className="grid gap-3 sm:grid-cols-3">
        <Card>
          <p className="text-xs text-[var(--color-muted)]">Doanh thu thuần trong ngày</p>
          <p className="text-2xl font-bold">{formatVnd(d.revenue)}</p>
        </Card>
        <Card>
          <p className="text-xs text-[var(--color-muted)]">Tổng số đơn</p>
          <p className="text-2xl font-bold">{d.orderCount}</p>
          <p className="text-xs text-[var(--color-muted)]">Tại chỗ: {d.dineInOrders} · Mang đi: {d.takeawayOrders}</p>
        </Card>
        <Card>
          <p className="text-xs text-[var(--color-muted)]">Trung bình mỗi đơn</p>
          <p className="text-2xl font-bold">{formatVnd(d.averageOrderValue)}</p>
        </Card>
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          <BarChart
            title="Đơn theo khung giờ"
            data={d.hourlyOrders.map((h) => ({ key: String(h.hour), label: `${h.hour}h`, value: h.orders }))}
          />
        </Card>

        <Card>
          <div className="grid gap-2">
            <h2 className="font-semibold">Việc cần xử lý</h2>
            {tasks.map((t) => (
              <Link
                key={t.label}
                to={t.to}
                className="flex items-center justify-between rounded-[var(--radius-md)] border border-[var(--color-border)] p-2.5 text-sm hover:border-[var(--color-accent)]"
              >
                <span>{t.label}</span>
                <span className="font-bold text-[var(--color-accent)]">{t.count}</span>
              </Link>
            ))}
          </div>
        </Card>
      </div>

      <Card>
        <div className="grid gap-2">
          <h2 className="font-semibold">Món bán chạy trong ngày</h2>
          {!d.topProducts.length ? (
            <p className="text-sm text-[var(--color-muted)]">Chưa có đơn phát sinh hôm nay.</p>
          ) : (
            <div className="grid gap-2 sm:grid-cols-2">
              {d.topProducts.map((p) => (
                <div key={p.productId} className="flex items-center justify-between text-sm">
                  <span>{p.productName} ({p.quantity} ly/phần)</span>
                  <span className="font-semibold">{formatVnd(p.grossSales)}</span>
                </div>
              ))}
            </div>
          )}
        </div>
      </Card>
    </main>
  );
}
