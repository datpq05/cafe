import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useSearchParams } from 'react-router';
import { BarChart } from '../../components/admin/BarChart';
import { EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import { formatVnd } from '../../utils/money';

function ExcelButton({ path, params, filename }: { path: string; params: Record<string, string>; filename: string }) {
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  async function download() {
    setError('');
    setLoading(true);
    try {
      await adminService.downloadExcel(path, params, filename);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Không thể xuất Excel.');
    } finally {
      setLoading(false);
    }
  }
  return <div><button type="button" className="btn" disabled={loading} onClick={() => void download()}>Xuất Excel</button>
    {error && <p role="alert">{error}</p>}</div>;
}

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
    <>
      <div className="head">
        <h1>Doanh thu</h1>
        <ExcelButton path="/api/admin/reports/sales/excel" params={{ from, to, groupBy }} filename={`doanh-thu-${from}-${to}.xlsx`} />
      </div>

      <div className="fg">
        <label className="f">
          Từ ngày
          <input className="in" type="date" value={from} onChange={(e) => updateParam('from', e.target.value)} />
        </label>
        <label className="f">
          Đến ngày
          <input className="in" type="date" value={to} onChange={(e) => updateParam('to', e.target.value)} />
        </label>
        <label className="f">
          Gộp theo
          <select
            aria-label="Gộp theo"
            className="in"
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
         <div className="kpis">
           <div className="kpi">
             <span className="mut">Doanh thu thuần</span>
             <b>{formatVnd(query.data.totalNetRevenue)}</b>
           </div>
           <div className="kpi">
             <span className="mut">Số đơn</span>
             <b>{query.data.totalOrders}</b>
           </div>
           <div className="kpi">
             <span className="mut">Hoàn tiền</span>
             <b>{formatVnd(query.data.totalRefundAmount)}</b>
           </div>
         </div>

         <section className="card col">
           <BarChart
             title="Biểu đồ doanh thu thuần"
             isMoney
             data={query.data.rows.map((r) => ({ key: r.key, label: r.label, value: r.netRevenue }))}
           />
         </section>

         <section className="card tw">
           <table className="grid-t">
             <thead>
               <tr>
                 <th>Nhóm</th>
                 <th className="r">Số đơn</th>
                 <th className="r">Hoàn</th>
                 <th className="r">Doanh thu thuần</th>
               </tr>
             </thead>
             <tbody>
               {query.data.rows.map((r) => (
                 <tr key={r.key}>
                   <td>{r.label}</td>
                   <td className="r">{r.orderCount}</td>
                   <td className="r">{formatVnd(r.refundAmount)}</td>
                   <td className="r b7">{formatVnd(r.netRevenue)}</td>
                 </tr>
               ))}
             </tbody>
           </table>
         </section>
       </>}
    </>
  );
}

export function AdminProfitReportPage() {
  const [month, setMonth] = useState(new Date().toISOString().slice(0, 7));
  const query = useQuery({
    queryKey: ['admin-profit-report', month],
    queryFn: ({ signal }) => adminService.profitReport(month, signal),
  });

  const lines = query.data
    ? [
        { label: 'Doanh thu thuần', text: formatVnd(query.data.revenue), bold: true },
        { label: 'Giá vốn (COGS)', text: `-${formatVnd(query.data.cogs)}` },
        { label: 'Chi phí lương', text: `-${formatVnd(query.data.payroll)}` },
        { label: 'Chi phí vận hành', text: `-${formatVnd(query.data.operating)}` },
        { label: 'Hao hụt kho', text: `-${formatVnd(query.data.shrinkage)}` },
        { label: 'Thu nhập khác', text: `+${formatVnd(query.data.otherIncome)}` },
      ]
    : [];

  return (
    <>
      <div className="head">
        <h1>Lãi lỗ</h1>
        <div className="row">
          <label className="f">
            Tháng
            <input className="in" type="month" value={month} onChange={(e) => setMonth(e.target.value)} />
          </label>
          <ExcelButton path="/api/admin/reports/profit/excel" params={{ month }} filename={`lai-lo-${month}.xlsx`} />
        </div>
      </div>

      {query.isPending ? <Skeleton title="Đang tải báo cáo lãi lỗ" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       <>
         {!query.data.payrollFinalized && query.data.note && (
           <p role="status" className="note y">{query.data.note}</p>
         )}
         <section className="card col">
           {lines.map((l) => (
             <div key={l.label} className="tr" style={{ gridTemplateColumns: '2fr 1fr', fontWeight: l.bold ? 700 : 400 }}>
               <span>{l.label}</span>
               <span className="r">{l.text}</span>
             </div>
           ))}
           <div className="tr tf" style={{ gridTemplateColumns: '2fr 1fr' }}>
             <span>Lợi nhuận trước thuế</span>
             <span className={`r ${query.data.profitBeforeTax < 0 ? 'bad' : 'ok'}`}>{formatVnd(query.data.profitBeforeTax)}</span>
           </div>
         </section>
       </>}
    </>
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
    <>
      <div className="head">
        <h1>Hiệu quả món</h1>
        <ExcelButton path="/api/admin/reports/products/excel" params={{ from, to }} filename={`hieu-qua-mon-${from}-${to}.xlsx`} />
      </div>
      <div className="fg">
        <label className="f">
          Từ ngày
          <input className="in" type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
        </label>
        <label className="f">
          Đến ngày
          <input className="in" type="date" value={to} onChange={(e) => setTo(e.target.value)} />
        </label>
      </div>
      {query.isPending ? <Skeleton title="Đang tải hiệu quả món" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.rows.length ? <EmptyState title="Chưa có số liệu bán món" description="Không có món bán ra trong kỳ này." /> :
       <section className="card tw">
         <table className="grid-t" style={{ minWidth: 800 }}>
           <thead>
             <tr>
               <th>Món</th>
               <th className="r">Đã bán</th>
               <th className="r">Doanh thu</th>
               <th className="r">Giá vốn</th>
               <th className="r">Lãi gộp</th>
               <th className="r">Tỷ lệ</th>
               <th>Nhóm</th>
             </tr>
           </thead>
           <tbody>
             {query.data.rows.map((r) => (
               <tr key={r.productId}>
                 <td><b>{r.productName}</b> <span className="mut sm">({r.categoryName})</span></td>
                 <td className="r">{r.qtySold}</td>
                 <td className="r">{formatVnd(r.grossRevenue)}</td>
                 <td className="r">{formatVnd(r.cost)}</td>
                 <td className="r b7">{formatVnd(r.profit)}</td>
                 <td className="r">{r.marginPercent}%</td>
                 <td>{r.quadrant && <span className="b u">{r.quadrant}</span>}</td>
               </tr>
             ))}
           </tbody>
         </table>
       </section>}
    </>
  );
}
