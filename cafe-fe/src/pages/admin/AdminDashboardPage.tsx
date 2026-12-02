import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router';
import { BarChart } from '../../components/admin/BarChart';
import { ErrorState, Skeleton } from '../../components/ui';
import { dashboardService } from '../../services/admin/dashboard.service';
import { useSession } from '../../stores/session';
import type { DashboardPeriod } from '../../types/admin-dashboard';
import { paymentMethodLabel, paymentProviderLabel } from '../../utils/labels';
import { formatVnd } from '../../utils/money';

export function AdminDashboardPage() {
  const [period, setPeriod] = useState<DashboardPeriod>('TODAY');
  const canReport = useSession((s) => s.session?.employee.permissions.includes('REPORT_VIEW') ?? false);
  const query = useQuery({
    queryKey: ['admin-dashboard', period],
    queryFn: ({ signal }) => dashboardService.get(period, signal),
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
          <h1>Tổng quan</h1>
        </div>
        <div className="seg" role="group" aria-label="Kỳ báo cáo">
          {([['TODAY', 'Hôm nay'], ['WEEK', 'Tuần'], ['MONTH', 'Tháng']] as const).map(([value, label]) => <button type="button" key={value} aria-pressed={period === value} disabled={value !== 'TODAY' && !canReport} onClick={() => setPeriod(value)}>{label}</button>)}
        </div>
      </div>

      <div className="kpis">
        <div className="kpi">
          <span className="mut">Doanh thu thuần</span>
          <b>{formatVnd(d.revenue)}</b>
          {d.revenueChangePercent != null && <span className="sm mut">{d.revenueChangePercent < 0 ? 'Giảm' : 'Tăng'} {Math.abs(d.revenueChangePercent)}% so với kỳ trước</span>}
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
        <div className="kpi"><span className="mut">Đơn hủy</span><b>{d.cancelledOrders ?? 0}</b><span>{formatVnd(d.cancelledOrderValue ?? 0)}</span></div>
      </div>

      <section className="card col">
        <h2>Doanh thu theo kênh thanh toán</h2>
        {!d.paymentRevenue?.length ? <p className="mut">Chưa có doanh thu thanh toán.</p> : d.paymentRevenue.map((p) => <div key={`${p.method}-${p.provider ?? ''}`} className="col g6">
          <div className="sb"><span>{paymentMethodLabel(p.method)}{p.provider ? ` · ${paymentProviderLabel(p.provider)}` : ''}</span><b>{formatVnd(p.revenue)}</b></div>
          <div className="bar" role="meter" aria-label={`Tỷ trọng ${paymentMethodLabel(p.method)}`} aria-valuemin={0} aria-valuemax={100} aria-valuenow={d.revenue > 0 ? Math.max(0, Math.min(100, p.revenue / d.revenue * 100)) : 0}><span style={{ display: 'block', width: `${d.revenue > 0 ? Math.max(0, Math.min(100, p.revenue / d.revenue * 100)) : 0}%`, background: 'var(--color-accent)', height: 8 }} /></div>
        </div>)}
      </section>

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
