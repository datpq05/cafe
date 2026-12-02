import { useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Badge, Button, Card, ConfirmDialog, EmptyState, ErrorState, Input, Modal, MoneyInput, PinDialog, Skeleton, type PinSubmitPayload } from '../../components/ui';
import { posService } from '../../services/pos.service';
import type { InvoiceResponse, PaymentMethod } from '../../types/pos';
import { formatDateTime } from '../../utils/datetime';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';

export function InvoicesPage() {
  const qc = useQueryClient();
  const [q, setQ] = useState('');
  const [detail, setDetail] = useState<InvoiceResponse | null>(null);
  const [refundConfirm, setRefundConfirm] = useState(false);
  const [refundPinOpen, setRefundPinOpen] = useState(false);
  const [refundAmount, setRefundAmount] = useState(0);
  const [refundReason, setRefundReason] = useState('');
  const [pinError, setPinError] = useState('');
  const [notice, setNotice] = useState('');
  const refundKeyRef = useRef(createIdempotencyKey());

  const listQuery = useQuery({
    queryKey: ['pos-invoices', q],
    queryFn: ({ signal }) => posService.listInvoices({ q: q.trim() || undefined, size: 30 }, signal),
  });

  async function openInvoice(orderId: number) {
    const inv = await posService.getInvoice(orderId);
    setDetail(inv);
    setRefundAmount(Math.max(0, inv.paidTotal - inv.refundedTotal));
  }

  async function handleRefundPin(pinPayload: PinSubmitPayload) {
    if (!detail) return;
    const paidPayment = detail.payments.find((p) => p.status === 'PAID' || p.status === 'REFUNDED');
    if (!paidPayment) {
      setPinError('Không tìm thấy giao dịch đã thanh toán để hoàn.');
      return;
    }
    setPinError('');
    try {
      const approval = await posService.approvePin({
        employeeCode: pinPayload.employeeCode ?? '',
        pin: pinPayload.pin,
        permission: 'ORDER_REFUND',
        target: `Hoàn tiền đơn ${detail.orderCode}`,
      });
      await posService.refundPayment(
        paidPayment.id,
        {
          amount: refundAmount,
          reason: refundReason.trim() || 'Hoàn tiền theo yêu cầu khách',
          method: (paidPayment.method as PaymentMethod) || 'CASH',
          approvalToken: approval.approvalToken,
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
    }
  }

  return (
    <main className="mx-auto grid max-w-5xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Hóa đơn</h1>
      <Input label="Tìm theo mã đơn hoặc SĐT" value={q} onChange={(e) => setQ(e.target.value)} />
      {notice && <p role="status" className="text-sm font-semibold text-[var(--color-success)]">{notice}</p>}

      {listQuery.isPending ? (
        <Skeleton title="Đang tải danh sách hóa đơn" />
      ) : listQuery.isError ? (
        <ErrorState description={listQuery.error.message} onRetry={() => void listQuery.refetch()} />
      ) : !listQuery.data.items.length ? (
        <EmptyState title="Chưa có hóa đơn" description="Hóa đơn sẽ xuất hiện sau khi đơn được tạo và thanh toán." />
      ) : (
        <div className="grid gap-3 md:grid-cols-2">
          {listQuery.data.items.map((inv) => (
            <Card key={inv.orderId}>
              <div className="flex items-center justify-between gap-2 text-sm">
                <div>
                  <p className="font-bold">{inv.orderCode}</p>
                  <p className="text-xs text-[var(--color-muted)]">{formatDateTime(inv.createdAt)}</p>
                  <p className="font-semibold">
                    Tổng: {formatVnd(inv.total)} · Đã thu: {formatVnd(inv.paidTotal)}
                    {inv.refundedTotal > 0 ? ` · Đã hoàn: ${formatVnd(inv.refundedTotal)}` : ''}
                  </p>
                </div>
                <div className="grid gap-1 justify-items-end">
                  <Badge variant={inv.paymentStatus === 'PAID' ? 'success' : 'warning'}>{inv.paymentStatus}</Badge>
                  <Button size="sm" variant="secondary" onClick={() => void openInvoice(inv.orderId)}>
                    Chi tiết & In
                  </Button>
                </div>
              </div>
            </Card>
          ))}
        </div>
      )}

      {detail && (
        <Modal
          open
          title={`Hóa đơn ${detail.orderCode}`}
          onClose={() => setDetail(null)}
          footer={
            <div className="flex flex-wrap gap-2">
              <Button variant="secondary" onClick={() => window.print()}>In 80mm</Button>
              {detail.paidTotal - detail.refundedTotal > 0 && (
                <Button variant="danger" onClick={() => setRefundConfirm(true)}>Hoàn tiền</Button>
              )}
            </div>
          }
        >
          <div className="receipt-80mm grid gap-2 text-sm">
            {detail.items.map((item) => (
              <div key={item.id} className="flex justify-between">
                <span>{item.quantity} × {item.productName} ({item.variantName})</span>
                <span>{formatVnd(item.lineTotal)}</span>
              </div>
            ))}
            <div className="flex justify-between border-t pt-2 font-bold">
              <span>Tổng đơn</span>
              <span>{formatVnd(detail.total)}</span>
            </div>
            <p className="text-xs text-[var(--color-muted)]">
              Còn hoàn được tối đa: {formatVnd(Math.max(0, detail.paidTotal - detail.refundedTotal))}
            </p>
          </div>
        </Modal>
      )}

      <ConfirmDialog
        open={refundConfirm}
        title="Xác nhận hoàn tiền?"
        description={`Số tiền còn hoàn được tối đa là ${formatVnd(detail ? Math.max(0, detail.paidTotal - detail.refundedTotal) : 0)}.`}
        confirmLabel="Tiếp tục nhập PIN"
        cancelLabel="Hủy"
        onCancel={() => setRefundConfirm(false)}
        onConfirm={() => { setRefundConfirm(false); setRefundPinOpen(true); }}
      />

      {refundPinOpen && detail && (
        <Modal open title="Thông tin hoàn tiền" onClose={() => setRefundPinOpen(false)}>
          <div className="grid gap-3">
            <MoneyInput
              label="Số tiền hoàn"
              value={refundAmount}
              maxValue={Math.max(0, detail.paidTotal - detail.refundedTotal)}
              onChange={setRefundAmount}
            />
            <Input label="Lý do hoàn tiền" value={refundReason} onChange={(e) => setRefundReason(e.target.value)} />
          </div>
        </Modal>
      )}

      <PinDialog
        open={refundPinOpen}
        requireEmployeeCode
        title="Duyệt hoàn tiền"
        description="Nhập mã nhân viên và PIN quản lý có quyền ORDER_REFUND."
        error={pinError}
        onCancel={() => setRefundPinOpen(false)}
        onSubmit={(p) => void handleRefundPin(p)}
      />
    </main>
  );
}
