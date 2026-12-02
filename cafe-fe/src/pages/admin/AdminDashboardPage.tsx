import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { BarChart } from '../../components/admin/BarChart';
import { ErrorState, Skeleton } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import { formatVnd } from '../../utils/money';

export function AdminDashboardPage() {
  const query = useQuery({
    queryKey: ['admin-dashboard'],
    queryFn: ({ signal }) => adminService.dashboard(signal),
  });

  if (query.isPending) {
    return (
      <>
        <div className="head"><h1>Tổng quan</h1></div>
        <Skeleton title="Đang tải tổng quan trong ngày" />
      </>
    );
  }

  if (query.isError) {
    return (
      <>
        <div className="head"><h1>Tổng quan</h1></div>
        <ErrorState description={query.error.message} onRetry={() => void query.refetch()} />
      </>
    );
  }

  const d = query.data;
  const tasks = [
    { label: 'Đơn nghỉ phép chờ duyệt', count: d.pendingTasks.leaveRequests, to: '/admin/shifts', tag: 'Ca', tone: 'y' },
    { label: 'Yêu cầu đổi ca chờ duyệt', count: d.pendingTasks.swapRequests, to: '/admin/shifts', tag: 'Ca', tone: 'y' },
    { label: 'Ca két chờ duyệt', count: d.pendingTasks.unapprovedCashShifts, to: '/admin/cash-shifts', tag: 'Két', tone: 'y' },
    { label: 'Nguyên liệu dưới mức tối thiểu', count: d.pendingTasks.lowOrNegativeStock, to: '/admin/inventory', tag: 'Kho', tone: 'r' },
    { label: 'Nguyên liệu sắp hết hạn', count: d.pendingTasks.expiringStock, to: '/admin/inventory', tag: 'Kho', tone: 'r' },
  ];

  return (
    <>
      <div className="head">
        <div>
          <h1>Tổng quan hôm nay ({d.businessDate})</h1>
        </div>
      </div>

      <div className="kpis">
        <div className="kpi">
          <span className="mut">Doanh thu thuần trong ngày</span>
          <b>{formatVnd(d.revenue)}</b>
        </div>
        <div className="kpi">
          <span className="mut">Tổng số đơn</span>
          <b>{d.orderCount}</b>
          <span className="sm mut">Tại chỗ: {d.dineInOrders} · Mang đi: {d.takeawayOrders}</span>
        </div>
        <div className="kpi">
          <span className="mut">Trung bình mỗi đơn</span>
          <b>{formatVnd(d.averageOrderValue)}</b>
        </div>
      </div>

      <div className="side">
        <section className="l card">
          <BarChart
            title="Đơn theo khung giờ"
            data={d.hourlyOrders.map((h) => ({ key: String(h.hour), label: `${h.hour}h`, value: h.orders }))}
          />
        </section>

        <section className="s card col">
          <h2>Việc cần xử lý</h2>
          {tasks.map((t) => (
            <Link key={t.label} to={t.to} className="opt">
              <span>{t.label}</span>
              <span className="row g6">
                <b className="acc">{t.count}</b>
                <span className={`b ${t.tone}`}>{t.tag}</span>
              </span>
            </Link>
          ))}
        </section>
      </div>

      <section className="card col">
        <h2>Món bán chạy trong ngày</h2>
        {!d.topProducts.length ? (
          <p className="mut">Chưa có đơn phát sinh hôm nay.</p>
        ) : (
          d.topProducts.map((p) => (
            <div key={p.productId} className="sb">
              <span>{p.productName} ({p.quantity} ly/phần)</span>
              <b className="num">{formatVnd(p.grossSales)}</b>
            </div>
          ))
        )}
      </section>
    </>
  );
}
