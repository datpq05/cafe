import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useSearchParams } from 'react-router';
import { BarChart } from '../../components/admin/BarChart';
import { Badge, Button, Card, EmptyState, ErrorState, Input, Skeleton } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import { formatVnd } from '../../utils/money';

function daysAgoIso(days: number): string {
  const d = new Date();
  d.setUTCDate(d.getUTCDate() - days);
  return d.toISOString().slice(0, 10);
}

export function AdminSalesReportPage() {
  const [params, setParams] = useSearchParams();
  const [defaults] = useState(() => ({ from: daysAgoIso(6), to: daysAgoIso(0) }));
  const from = params.get('from') ?? defaults.from;
  const to = params.get('to') ?? defaults.to;
  const groupBy = params.get('groupBy') ?? 'DAY';

  const query = useQuery({
    queryKey: ['admin-sales-report', from, to, groupBy],
    queryFn: ({ signal }) => adminService.salesReport({ from, to, groupBy }, signal),
  });

  function updateParam(key: string, val: string) {
    const next = new URLSearchParams(params);
    next.set(key, val);
    setParams(next);
  }

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <div className="flex flex-wrap items-end justify-between gap-2">
        <h1 className="font-serif text-2xl font-bold">Doanh thu</h1>
        <Button
          size="sm"
          variant="secondary"
          onClick={() => void adminService.downloadExcel('/api/admin/reports/sales/excel', { from, to, groupBy }, `doanh-thu-${from}-${to}.xlsx`)}
        >
          Xuất Excel
        </Button>
      </div>

      <div className="grid gap-3 sm:grid-cols-3">
        <Input label="Từ ngày" type="date" value={from} onChange={(e) => updateParam('from', e.target.value)} />
        <Input label="Đến ngày" type="date" value={to} onChange={(e) => updateParam('to', e.target.value)} />
        <label className="grid gap-1 text-sm font-medium">
          Gộp theo
          <select
            aria-label="Gộp theo"
            className="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-2"
            value={groupBy}
            onChange={(e) => updateParam('groupBy', e.target.value)}
          >
            <option value="DAY">Theo ngày</option>
            <option value="MONTH">Theo tháng</option>
            <option value="CATEGORY">Theo danh mục</option>
            <option value="CHANNEL">Theo kênh</option>
            <option value="METHOD">Theo hình thức</option>
            <option value="CASHIER">Theo thu ngân</option>
          </select>
        </label>
      </div>

      {query.isPending ? <Skeleton title="Đang tải báo cáo doanh thu" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.rows.length ? <EmptyState title="Không có số liệu" description="Không có đơn hàng trong khoảng ngày đã chọn." /> :
       <>
         <div className="grid gap-3 sm:grid-cols-3">
           <Card>
             <p className="text-xs text-[var(--color-muted)]">Số đơn</p>
             <p className="text-xl font-bold">{query.data.totalOrders}</p>
           </Card>
           <Card>
             <p className="text-xs text-[var(--color-muted)]">Hoàn tiền</p>
             <p className="text-xl font-bold">{formatVnd(query.data.totalRefundAmount)}</p>
           </Card>
           <Card>
             <p className="text-xs text-[var(--color-muted)]">Doanh thu thuần</p>
             <p className="text-xl font-bold">{formatVnd(query.data.totalNetRevenue)}</p>
           </Card>
         </div>

         <Card>
           <BarChart
             title="Biểu đồ doanh thu thuần"
             isMoney
             data={query.data.rows.map((r) => ({ key: r.key, label: r.label, value: r.netRevenue }))}
           />
         </Card>

         <Card>
           <div className="overflow-x-auto">
             <table className="w-full border-collapse text-left text-sm">
               <thead>
                 <tr className="border-b border-[var(--color-border)]">
                   <th className="py-2 pr-3">Nhóm</th>
                   <th className="py-2 pr-3 text-right">Số đơn</th>
                   <th className="py-2 pr-3 text-right">Hoàn</th>
                   <th className="py-2 text-right">Doanh thu thuần</th>
                 </tr>
               </thead>
               <tbody>
                 {query.data.rows.map((r) => (
                   <tr key={r.key} className="border-b border-[var(--color-border)]">
                     <td className="py-2 pr-3">{r.label}</td>
                     <td className="py-2 pr-3 text-right">{r.orderCount}</td>
                     <td className="py-2 pr-3 text-right">{formatVnd(r.refundAmount)}</td>
                     <td className="py-2 text-right font-semibold">{formatVnd(r.netRevenue)}</td>
                   </tr>
                 ))}
               </tbody>
             </table>
           </div>
         </Card>
       </>}
    </main>
  );
}

export function AdminProfitReportPage() {
  const [month, setMonth] = useState(new Date().toISOString().slice(0, 7));
  const query = useQuery({
    queryKey: ['admin-profit-report', month],
    queryFn: ({ signal }) => adminService.profitReport(month, signal),
  });

  return (
    <main className="mx-auto grid max-w-4xl gap-4 p-4">
      <div className="flex flex-wrap items-end justify-between gap-2">
        <h1 className="font-serif text-2xl font-bold">Lãi lỗ</h1>
        <div className="flex items-end gap-2">
          <Input label="Tháng" type="month" value={month} onChange={(e) => setMonth(e.target.value)} />
          <Button size="sm" variant="secondary" onClick={() => void adminService.downloadExcel('/api/admin/reports/profit/excel', { month }, `lai-lo-${month}.xlsx`)}>
            Xuất Excel
          </Button>
        </div>
      </div>

      {query.isPending ? <Skeleton title="Đang tải báo cáo lãi lỗ" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       <Card>
         <div className="grid gap-2 text-sm">
           {!query.data.payrollFinalized && query.data.note && (
             <p role="status" className="rounded bg-[var(--color-warning-bg)] p-2 font-medium text-[var(--color-warning-text)]">
               {query.data.note}
             </p>
           )}
           <div className="flex justify-between"><span>Doanh thu thuần</span><span className="font-semibold">{formatVnd(query.data.revenue)}</span></div>
           <div className="flex justify-between"><span>Giá vốn (COGS)</span><span>-{formatVnd(query.data.cogs)}</span></div>
           <div className="flex justify-between"><span>Chi phí lương</span><span>-{formatVnd(query.data.payroll)}</span></div>
           <div className="flex justify-between"><span>Chi phí vận hành</span><span>-{formatVnd(query.data.operating)}</span></div>
           <div className="flex justify-between"><span>Hao hụt kho</span><span>-{formatVnd(query.data.shrinkage)}</span></div>
           <div className="flex justify-between"><span>Thu nhập khác</span><span>+{formatVnd(query.data.otherIncome)}</span></div>
           <div className="flex justify-between border-t border-[var(--color-border)] pt-2 text-lg font-bold">
             <span>Lợi nhuận trước thuế</span>
             <span>{formatVnd(query.data.profitBeforeTax)}</span>
           </div>
         </div>
       </Card>}
    </main>
  );
}

export function AdminProductsReportPage() {
  const [from, setFrom] = useState(() => daysAgoIso(29));
  const [to, setTo] = useState(() => daysAgoIso(0));

  const query = useQuery({
    queryKey: ['admin-products-report', from, to],
    queryFn: ({ signal }) => adminService.productsReport({ from, to }, signal),
  });

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <div className="flex flex-wrap items-end justify-between gap-2">
        <h1 className="font-serif text-2xl font-bold">Hiệu quả món</h1>
        <Button size="sm" variant="secondary" onClick={() => void adminService.downloadExcel('/api/admin/reports/products/excel', { from, to }, `hieu-qua-mon-${from}-${to}.xlsx`)}>
          Xuất Excel
        </Button>
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        <Input label="Từ ngày" type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
        <Input label="Đến ngày" type="date" value={to} onChange={(e) => setTo(e.target.value)} />
      </div>
      {query.isPending ? <Skeleton title="Đang tải hiệu quả món" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.rows.length ? <EmptyState title="Chưa có số liệu bán món" description="Không có món bán ra trong kỳ này." /> :
       <div className="grid gap-2">
         {query.data.rows.map((r) => (
           <Card key={r.productId}>
             <div className="flex items-center justify-between text-sm">
               <div>
                 <p className="font-bold">{r.productName} ({r.categoryName})</p>
                 <p className="text-xs text-[var(--color-muted)]">SL: {r.qtySold} · Tỷ lệ lãi: {r.marginPercent}%</p>
               </div>
               <div className="flex items-center gap-2">
                 <span className="font-semibold">{formatVnd(r.profit)}</span>
                 {r.quadrant && <Badge variant="info">{r.quadrant}</Badge>}
               </div>
             </div>
           </Card>
         ))}
       </div>}
    </main>
  );
}
