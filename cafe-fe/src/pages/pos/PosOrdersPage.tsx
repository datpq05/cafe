import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate, useParams } from 'react-router';
import { Badge, Button, Card, EmptyState, ErrorState, Input, Modal, PinDialog, Skeleton, Tabs, type PinSubmitPayload } from '../../components/ui';
import { ApiRequestError } from '../../services/http';
import { posService } from '../../services/pos.service';
import { useSession } from '../../stores/session';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';

export function PosOrdersPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const qc = useQueryClient();
  const permissions = useSession((s) => s.session?.employee.permissions ?? []);
  const canCreate = permissions.includes('ORDER_CREATE');
  const canPay = permissions.includes('ORDER_PAYMENT');

  const [statusFilter, setStatusFilter] = useState('');
  const [actionError, setActionError] = useState('');
  const [cancelOrderId, setCancelOrderId] = useState<number | null>(null);
  const [cancelReason, setCancelReason] = useState('');
  const [pinError, setPinError] = useState('');

  const listQuery = useQuery({
    queryKey: ['pos-orders', statusFilter],
    queryFn: ({ signal }) => posService.listOrders({ status: statusFilter || undefined, size: 50 }, signal),
  });

  const selectedId = id ? Number(id) : null;
  const detailQuery = useQuery({
    queryKey: ['pos-order', selectedId],
    queryFn: ({ signal }) => posService.getOrder(selectedId!, signal),
    enabled: selectedId !== null && Number.isSafeInteger(selectedId) && selectedId > 0,
  });

  async function runAction(fn: () => Promise<unknown>, orderId: number) {
    setActionError('');
    try {
      await fn();
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['pos-orders'] }),
        qc.invalidateQueries({ queryKey: ['pos-order', orderId] }),
      ]);
    } catch (err) {
      if (err instanceof ApiRequestError && err.code === 'STALE_DATA') {
        setActionError('Đơn hàng vừa được cập nhật ở máy khác, đã tải lại dữ liệu mới nhất.');
        await qc.invalidateQueries({ queryKey: ['pos-order', orderId] });
      } else {
        setActionError(err instanceof Error ? err.message : 'Thao tác không thành công.');
      }
    }
  }

  async function handleCancelWithPin(pinPayload: PinSubmitPayload) {
    if (!cancelOrderId || !cancelReason.trim()) {
      setPinError('Vui lòng nhập lý do hủy đơn.');
      return;
    }
    setPinError('');
    try {
      const approval = await posService.approvePin({
        employeeCode: pinPayload.employeeCode ?? '',
        pin: pinPayload.pin,
        permission: 'ORDER_CANCEL',
        target: `Hủy đơn #${cancelOrderId}`,
      });
      await posService.cancelOrder(cancelOrderId, {
        reason: cancelReason.trim(),
        approvalToken: approval.approvalToken,
      });
      setCancelOrderId(null);
      setCancelReason('');
      await qc.invalidateQueries({ queryKey: ['pos-orders'] });
    } catch (err) {
      setPinError(err instanceof Error ? err.message : 'Không hủy được đơn.');
    }
  }

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Đơn hàng</h1>
      <Tabs
        activeId={statusFilter}
        onChange={setStatusFilter}
        items={[
          { id: '', label: 'Tất cả' },
          { id: 'PENDING', label: 'Chờ xác nhận' },
          { id: 'CONFIRMED', label: 'Đã nhận' },
          { id: 'PREPARING', label: 'Đang pha' },
          { id: 'READY', label: 'Sẵn sàng' },
          { id: 'COMPLETED', label: 'Hoàn thành' },
        ]}
      />

      {actionError && <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">{actionError}</p>}

      {listQuery.isPending ? (
        <Skeleton title="Đang tải danh sách đơn" />
      ) : listQuery.isError ? (
        <ErrorState description={listQuery.error.message} onRetry={() => void listQuery.refetch()} />
      ) : !listQuery.data.items.length ? (
        <EmptyState title="Không có đơn nào" description="Tạo đơn mới tại màn Bán hàng." actionLabel="Tạo đơn" onAction={() => void navigate('/pos')} />
      ) : (
        <div className="grid gap-3 md:grid-cols-2">
          {listQuery.data.items.map((o) => {
            const canConfirm = canCreate && o.status === 'PENDING' && (o.channel === 'DINE_IN' || o.paymentStatus === 'PAID');
            const canComplete = canCreate && o.status === 'READY' && o.paymentStatus === 'PAID';
            const canCollect = canPay && o.paymentStatus !== 'PAID' && o.status !== 'CANCELLED';
            return (
              <Card key={o.id}>
                <div className="grid gap-2 text-sm">
                  <div className="flex items-center justify-between">
                    <Link className="font-bold underline" to={`/pos/orders/${o.id}`}>{o.code}</Link>
                    <div className="flex gap-1">
                      <Badge variant={o.status === 'COMPLETED' ? 'success' : 'info'}>{o.status}</Badge>
                      <Badge variant={o.paymentStatus === 'PAID' ? 'success' : 'warning'}>{o.paymentStatus}</Badge>
                    </div>
                  </div>
                  <p className="text-xs text-[var(--color-muted)]">
                    {o.channel === 'DINE_IN' ? `Bàn ${o.tableCode ?? ''}` : `Mang đi #${o.queueNumber ?? '--'}`} · {formatDateTime(o.createdAt)}
                  </p>
                  <p className="font-semibold">{formatVnd(o.total)}</p>
                  <div className="flex flex-wrap gap-2">
                    {canConfirm && (
                      <Button size="sm" variant="primary" onClick={() => void runAction(() => posService.confirmOrder(o.id), o.id)}>
                        Xác nhận đơn
                      </Button>
                    )}
                    {canComplete && (
                      <Button size="sm" variant="primary" onClick={() => void runAction(() => posService.completeOrder(o.id), o.id)}>
                        Hoàn thành
                      </Button>
                    )}
                    {canCollect && (
                      <Button size="sm" variant="secondary" onClick={() => void navigate(`/pos/pay/${o.id}`)}>
                        Thu tiền
                      </Button>
                    )}
                    {o.status !== 'COMPLETED' && o.status !== 'CANCELLED' && (
                      <Button size="sm" variant="ghost" onClick={() => setCancelOrderId(o.id)}>
                        Hủy đơn
                      </Button>
                    )}
                  </div>
                </div>
              </Card>
            );
          })}
        </div>
      )}

      {detailQuery.data && (
        <Card>
          <div className="grid gap-2 text-sm">
            <h2 className="font-serif text-lg font-bold">Chi tiết {detailQuery.data.code}</h2>
            {detailQuery.data.items.map((item) => (
              <div key={item.id} className="flex justify-between">
                <span>{item.quantity} × {item.productName} ({item.variantName})</span>
                <span>{formatVnd(item.lineTotal)}</span>
              </div>
            ))}
          </div>
        </Card>
      )}

      <PinDialog
        open={cancelOrderId !== null}
        requireEmployeeCode
        title="Duyệt hủy đơn"
        description="Món đã pha cần mã nhân viên và PIN quản lý có quyền ORDER_CANCEL."
        error={pinError}
        onCancel={() => setCancelOrderId(null)}
        onSubmit={(p) => void handleCancelWithPin(p)}
      />

      {cancelOrderId !== null && (
        <Modal open title={`Lý do hủy đơn #${cancelOrderId}`} onClose={() => setCancelOrderId(null)}>
          <Input label="Lý do hủy" value={cancelReason} onChange={(e) => setCancelReason(e.target.value)} />
        </Modal>
      )}
    </main>
  );
}
