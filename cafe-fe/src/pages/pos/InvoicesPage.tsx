import { useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Button, ConfirmDialog, EmptyState, ErrorState, Input, Modal, MoneyInput, Skeleton } from '../../components/ui';
import { posService } from '../../services/pos.service';
import type { InvoiceResponse, PaymentResponse } from '../../types/pos';
import { formatDateTime } from '../../utils/datetime';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';
import { paymentStatusLabel } from '../../utils/labels';
import { useSession } from '../../stores/session';

function refundableAmount(payment: PaymentResponse): number | null {
  if (!Number.isSafeInteger(payment.amount) || payment.amount <= 0 || !Array.isArray(payment.refunds)) return null;
  if (!payment.refunds.every(r => Number.isSafeInteger(r.amount) && r.amount > 0)) return null;
  const refunded = payment.refunds.reduce((sum, r) => sum + r.amount, 0);
  if (!Number.isSafeInteger(refunded) || refunded > payment.amount) return null;
  return payment.amount - refunded;
}

export function InvoicesPage() {
  const qc = useQueryClient();
  const [q, setQ] = useState('');
  const [detail, setDetail] = useState<InvoiceResponse | null>(null);
  const [refundConfirm, setRefundConfirm] = useState(false);
  const [refundPinOpen, setRefundPinOpen] = useState(false);
  const [refundAmount, setRefundAmount] = useState(0);
  const [validRefund, setValidRefund] = useState(true);
  const [paymentId, setPaymentId] = useState<number | null>(null);
  const [refundReason, setRefundReason] = useState('');
  const [pinError, setPinError] = useState('');
  const [refunding, setRefunding] = useState(false);
  const refundingRef = useRef(false);
  const [notice, setNotice] = useState('');
  const refundKeyRef = useRef(createIdempotencyKey());
  const canRefund = useSession(s => !!s.session?.employee.permissions.includes('ORDER_REFUND') && s.session.employee.permissions.includes('ORDER_PAYMENT'));
  const selectedPayment = detail?.payments.find(p => p.id === paymentId && (p.status === 'PAID' || p.status === 'REFUNDED'));
  const remaining = selectedPayment ? refundableAmount(selectedPayment) : null;

  const listQuery = useQuery({
    queryKey: ['pos-invoices', q],
    queryFn: ({ signal }) => posService.listInvoices({ q: q.trim() || undefined, size: 30 }, signal),
  });

  async function openInvoice(orderId: number) {
    const inv = await posService.getInvoice(orderId);
    setDetail(inv);
    setPaymentId(null);
    setRefundAmount(0);
  }

  async function handleRefund() {
    if (!detail || refundingRef.current || !canRefund || !selectedPayment || remaining === null || !validRefund || refundAmount <= 0 || refundAmount > remaining) return;
    setPinError('');
    refundingRef.current = true;
    setRefunding(true);
    try {
      await posService.refundPayment(
        selectedPayment.id,
        {
          amount: refundAmount,
          reason: refundReason.trim() || 'Hoàn tiền theo yêu cầu khách',
          method: selectedPayment.method,
        },
        refundKeyRef.current,
      );
      refundKeyRef.current = createIdempotencyKey();
      setRefundPinOpen(false);
      setNotice(`Đã hoàn ${formatVnd(refundAmount)} cho đơn ${detail.orderCode}.`);
      await openInvoice(detail.orderId);
      await qc.invalidateQueries({ queryKey: ['pos-invoices'] });
    } catch (err) {
      setPinError(err instanceof Error ? err.message : 'Hoàn tiền không thành công.');
    } finally {
      refundingRef.current = false;
      setRefunding(false);
    }
  }

  return (
    <>
      <div className="head">
        <h1>Hóa đơn</h1>
        <div style={{ maxWidth: 320, width: '100%' }}>
          <Input label="Tìm theo mã đơn hoặc SĐT" value={q} onChange={(e) => setQ(e.target.value)} />
        </div>
      </div>
      {notice && <p role="status" className="ok b7">{notice}</p>}

      {listQuery.isPending ? (
        <Skeleton title="Đang tải danh sách hóa đơn" />
      ) : listQuery.isError ? (
        <ErrorState description={listQuery.error.message} onRetry={() => void listQuery.refetch()} />
      ) : !listQuery.data.items.length ? (
        <EmptyState title="Chưa có hóa đơn" description="Hóa đơn sẽ xuất hiện sau khi đơn được tạo và thanh toán." />
      ) : (
        <section className="card">
          <div className="tw">
            <div className="t" style={{ minWidth: 640 }}>
              <div className="tr th" style={{ gridTemplateColumns: '90px 150px 1fr 120px 150px' }}>
                <span>Đơn</span>
                <span>Thời gian</span>
                <span>Thanh toán</span>
                <span>Trạng thái</span>
                <span className="r">&nbsp;</span>
              </div>
              {listQuery.data.items.map((inv) => (
                <div key={inv.orderId} className="tr" style={{ gridTemplateColumns: '90px 150px 1fr 120px 150px' }}>
                  <b>{inv.orderCode}</b>
                  <span className="sm mut">{formatDateTime(inv.createdAt)}</span>
                  <span>
                    Tổng: {formatVnd(inv.total)} · Đã thu: {formatVnd(inv.paidTotal)}
                    {inv.refundedTotal > 0 ? ` · Đã hoàn: ${formatVnd(inv.refundedTotal)}` : ''}
                  </span>
                  <span className={`b ${inv.paymentStatus === 'PAID' ? 'g' : 'y'}`}>{paymentStatusLabel(inv.paymentStatus)}</span>
                  <span className="r">
                    <button type="button" className="btn s" onClick={() => void openInvoice(inv.orderId)}>
                      Chi tiết & In
                    </button>
                  </span>
                </div>
              ))}
            </div>
          </div>
        </section>
      )}

      {detail && (
        <Modal
          open
          title={`Hóa đơn ${detail.orderCode}`}
          onClose={() => setDetail(null)}
          footer={
            <div className="flex flex-wrap gap-2">
              <Button variant="secondary" onClick={() => window.print()}>In 80mm</Button>
              {canRefund && detail.paidTotal - detail.refundedTotal > 0 && (
                <Button variant="danger" onClick={() => { setPinError(''); setRefundConfirm(true); }}>Hoàn tiền</Button>
              )}
            </div>
          }
        >
          <div className="receipt-80mm paper num">
            {detail.items.map((item) => (
              <div key={item.id} className="sb">
                <span>{item.quantity} × {item.productName} ({item.variantName})</span>
                <span>{formatVnd(item.lineTotal)}</span>
              </div>
            ))}
            <hr className="hr" />
            <div className="sb b7">
              <span>Tổng đơn</span>
              <span>{formatVnd(detail.total)}</span>
            </div>
            <p className="sm mut">
              Còn hoàn được tối đa: {formatVnd(Math.max(0, detail.paidTotal - detail.refundedTotal))}
            </p>
          </div>
        </Modal>
      )}

      <ConfirmDialog
        open={refundConfirm}
        title="Xác nhận hoàn tiền?"
        description={`Số tiền còn hoàn được tối đa là ${formatVnd(detail ? Math.max(0, detail.paidTotal - detail.refundedTotal) : 0)}.`}
        confirmLabel="Tiếp tục"
        cancelLabel="Hủy"
        onCancel={() => setRefundConfirm(false)}
        onConfirm={() => { setRefundConfirm(false); setRefundPinOpen(true); }}
      />

      {refundPinOpen && detail && (
        <Modal open title="Thông tin hoàn tiền" loading={refunding} onClose={() => setRefundPinOpen(false)}>
          <div className="grid gap-3">
            <label className="f">Giao dịch thanh toán
              <select className="in" value={paymentId ?? ''} disabled={refunding} onChange={e => {
                const next = detail.payments.find(p => p.id === Number(e.target.value));
                setPaymentId(next?.id ?? null);
                setRefundAmount(next ? refundableAmount(next) ?? 0 : 0);
                setPinError('');
              }}>
                <option value="">Chọn giao dịch</option>
                {detail.payments.filter(p => p.status === 'PAID' || p.status === 'REFUNDED').map(p => {
                  const available = refundableAmount(p);
                  return <option key={p.id} value={p.id} disabled={available === null || available <= 0}>
                    #{p.id} · {p.method} · {available === null ? 'Không xác định được số tiền còn hoàn' : `Còn hoàn ${formatVnd(available)}`}
                  </option>;
                })}
              </select>
            </label>
            {remaining === null && <p role="status">Chọn giao dịch có số tiền còn hoàn xác định được.</p>}
            <MoneyInput
              key={paymentId ?? 'none'}
              label="Số tiền hoàn"
              value={refundAmount}
              maxValue={remaining ?? 0}
              onChange={setRefundAmount}
              onValidityChange={setValidRefund}
              disabled={remaining === null || refunding}
            />
            <Input label="Lý do hoàn tiền" value={refundReason} onChange={(e) => setRefundReason(e.target.value)} />
            {pinError && <p role="alert">{pinError}</p>}
            <Button variant="primary" loading={refunding} disabled={!validRefund || remaining === null || refundAmount <= 0 || refundAmount > remaining} onClick={() => void handleRefund()}>Xác nhận hoàn tiền</Button>
          </div>
        </Modal>
      )}

    </>
  );
}
