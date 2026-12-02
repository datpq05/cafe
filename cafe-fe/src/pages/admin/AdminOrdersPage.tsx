import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useSearchParams } from 'react-router';
import { EmptyState, ErrorState, Modal, Pagination, Skeleton, Tabs } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import { crmService } from '../../services/admin/crm.service';
import { useSession } from '../../stores/session';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';
import { orderChannelLabel, orderSourceLabel, orderStatusLabel, paymentStatusLabel } from '../../utils/labels';

export function AdminOrdersPage() {
  const [params, setParams] = useSearchParams();
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [invoiceId, setInvoiceId] = useState<number | null>(null);
  const [buyerName, setBuyerName] = useState('');
  const [buyerTaxCode, setBuyerTaxCode] = useState('');
  const [buyerEmail, setBuyerEmail] = useState('');
  const canInvoice = useSession((s) => s.session?.employee.permissions.includes('REPORT_VIEW') ?? false);
  const qc = useQueryClient();
  const invoice = useMutation({
    mutationFn: (id: number) => crmService.requestInvoice(id, {
      buyerName: buyerName.trim() || undefined,
      buyerTaxCode: buyerTaxCode.trim() || undefined,
      buyerEmail: buyerEmail.trim() || undefined,
    }),
    onSuccess: async () => {
      setInvoiceId(null);
      await qc.invalidateQueries({ queryKey: ['admin-einvoices'] });
    },
  });
  const status = params.get('status') ?? '';
  const page = Math.max(0, Number(params.get('page')) || 0);

  const query = useQuery({
    queryKey: ['admin-orders', status, page],
    queryFn: ({ signal }) => adminService.listOrders({ status: status || undefined, page, size: 20 }, signal),
  });

  function updateFilter(key: string, val: string) {
    const next = new URLSearchParams(params);
    if (key !== 'page') next.delete('page');
    if (val) next.set(key, val);
    else next.delete(key);
    setParams(next);
  }

  const items = query.data?.items ?? [];
  const selected = items.find((o) => o.id === selectedId) ?? items[0];
  const cols = '110px 1.2fr 1fr 1fr 120px';

  return (
    <>
      <div className="head"><h1>Đơn hàng</h1></div>
      {invoice.isSuccess && <p role="status">Đã gửi yêu cầu xuất hóa đơn điện tử mô phỏng.</p>}
      <div className="row">
        <Tabs
          activeId={status}
          onChange={(v) => updateFilter('status', v)}
          items={[
            { id: '', label: 'Tất cả' },
            { id: 'PENDING', label: 'Chờ' },
            { id: 'PREPARING', label: 'Đang pha' },
            { id: 'COMPLETED', label: 'Hoàn thành' },
            { id: 'CANCELLED', label: 'Đã hủy' },
          ]}
        />
      </div>

      {query.isPending ? (
        <Skeleton title="Đang tải đơn hàng" />
      ) : query.isError ? (
        <ErrorState description={query.error.message} onRetry={() => void query.refetch()} />
      ) : !items.length ? (
        <EmptyState title="Không có đơn nào" description="Thử đổi bộ lọc trạng thái." />
      ) : (
        <>
          <div className="side">
            <section className="l card tw" aria-label="Danh sách đơn hàng">
              <div className="t">
                <div className="tr th" style={{ gridTemplateColumns: cols }}>
                  <span>Đơn</span>
                  <span>Thời gian</span>
                  <span>Kênh</span>
                  <span>Trạng thái</span>
                  <span className="r">Tổng</span>
                </div>
                {items.map((o) => (
                  <button
                    key={o.id}
                    type="button"
                    className="tr"
                    aria-pressed={selected?.id === o.id}
                    onClick={() => setSelectedId(o.id)}
                    style={{
                      gridTemplateColumns: cols,
                      width: '100%',
                      textAlign: 'left',
                      background: selected?.id === o.id ? 'var(--color-option-active)' : 'transparent',
                      borderTop: 0,
                      borderLeft: 0,
                      borderRight: 0,
                      minHeight: 44,
                    }}
                  >
                    <b>{o.code}</b>
                    <span>{formatDateTime(o.createdAt)}</span>
                    <span>{orderChannelLabel(o.channel)} · {o.cashierName ?? orderSourceLabel(o.source)}</span>
                    <span className={`b ${o.status === 'COMPLETED' ? 'g' : 'u'}`}>{orderStatusLabel(o.status)}</span>
                    <span className="r">{formatVnd(o.netRevenue)}</span>
                  </button>
                ))}
              </div>
            </section>

            {selected ? (
              <aside className="s card col" aria-label="Chi tiết đơn">
                <h2>{selected.code}</h2>
                <p className="sm mut">{formatDateTime(selected.createdAt)} · {orderChannelLabel(selected.channel)} · {selected.cashierName ?? orderSourceLabel(selected.source)}</p>
                <div className="sb"><span>Tạm tính</span><span className="num">{formatVnd(selected.subtotal)}</span></div>
                <div className="sb"><span>Giảm giá</span><span className="num">{formatVnd(selected.discountAmount)}</span></div>
                <div className="sb"><span>Giảm bằng điểm</span><span className="num">{formatVnd(selected.pointsDiscount)}</span></div>
                <hr className="hr" />
                <div className="sb"><b>Tổng</b><b className="num">{formatVnd(selected.total)}</b></div>
                <div className="sb bad"><span>Đã hoàn</span><span className="num">{formatVnd(selected.refunded)}</span></div>
                <div className="sb"><b>Doanh thu thuần</b><b className="num">{formatVnd(selected.netRevenue)}</b></div>
                <div className="sb"><span>Thanh toán</span><span className="b">{paymentStatusLabel(selected.paymentStatus)}</span></div>
                {canInvoice && selected.paymentStatus === 'PAID' && <button type="button" className="btn p" onClick={() => { invoice.reset(); setInvoiceId(selected.id); }}>Xuất HĐĐT</button>}
              </aside>
            ) : null}
          </div>
          <Pagination
            page={query.data.page}
            size={query.data.size}
            total={query.data.total}
            onPageChange={(next) => updateFilter('page', String(next))}
          />
        </>
      )}
      {invoiceId !== null && <Modal open title="Yêu cầu hóa đơn điện tử (mô phỏng)" onClose={() => setInvoiceId(null)}
        footer={<button type="button" className="btn p" disabled={invoice.isPending} onClick={() => invoice.mutate(invoiceId)}>Gửi yêu cầu</button>}>
        <div className="col">
          <label className="f">Tên người mua<input className="in" value={buyerName} onChange={(e) => setBuyerName(e.target.value)} /></label>
          <label className="f">Mã số thuế<input className="in" value={buyerTaxCode} onChange={(e) => setBuyerTaxCode(e.target.value)} /></label>
          <label className="f">Email<input className="in" type="email" value={buyerEmail} onChange={(e) => setBuyerEmail(e.target.value)} /></label>
          {invoice.isError && <p role="alert">{invoice.error.message}</p>}
        </div>
      </Modal>}
    </>
  );
}
