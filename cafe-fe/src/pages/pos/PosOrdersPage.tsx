import { useEffect, useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useLocation, useNavigate, useParams } from 'react-router';
import { ConfirmDialog, EmptyState, ErrorState, Input, Modal, PinDialog, Skeleton, Tabs, type PinSubmitPayload } from '../../components/ui';
import { ApiRequestError } from '../../services/http';
import { posService } from '../../services/pos.service';
import { useSession } from '../../stores/session';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';
import { kitchenStatusLabel, orderStatusLabel, paymentStatusLabel } from '../../utils/labels';
import type { PosOrderResponse } from '../../types/pos';
import type { CustomerOrderItemResponse } from '../../types/customer';
import { menuService } from '../../services/menu.service';
import { beginPendingWrite, completePendingWrite, pendingWrites } from '../../utils/pendingWrite';

export function PosOrdersPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const qc = useQueryClient();
  const canCreate = useSession((s) => s.session?.employee.permissions.includes('ORDER_CREATE') ?? false);
  const canPay = useSession((s) => s.session?.employee.permissions.includes('ORDER_PAYMENT') ?? false);

  const [statusFilter, setStatusFilter] = useState('');
  const [actionError, setActionError] = useState('');
  const [cancelOrderId, setCancelOrderId] = useState<number | null>(null);
  const [cancelReason, setCancelReason] = useState('');
  const [pinError, setPinError] = useState('');
  const [cancelStage, setCancelStage] = useState<'reason' | 'confirm' | 'pin'>('reason');
  const [cancelling, setCancelling] = useState(false);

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

  // Mở từ sơ đồ bàn: chi tiết đơn là thứ cần thấy ngay, kèm đường quay lại sơ đồ bàn.
  const fromTables = (useLocation().state as { from?: string } | null)?.from === 'tables';
  const detailRef = useRef<HTMLElement>(null);
  useEffect(() => {
    if (selectedId === null || !detailRef.current) return;
    detailRef.current.focus({ preventScroll: true });
    // Màn hẹp (danh sách và chi tiết xếp dọc): cuộn tới chi tiết thay vì bắt người dùng tự cuộn.
    if (window.matchMedia?.('(max-width: 900px)').matches) {
      detailRef.current.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
    }
  }, [selectedId]);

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
    if (cancelling) return;
    if (!cancelOrderId || !cancelReason.trim()) {
      setPinError('Vui lòng nhập lý do hủy đơn.');
      return;
    }
    setPinError('');
    setCancelling(true);
    try {
      const approval = await posService.approvePin({
        employeeCode: pinPayload.employeeCode ?? '',
        pin: pinPayload.pin,
        permission: 'ORDER_CANCEL',
        target: `order:${cancelOrderId}`,
      });
      await posService.cancelOrder(cancelOrderId, {
        reason: cancelReason.trim(),
        approvalToken: approval.approvalToken,
      });
      setCancelOrderId(null);
      setCancelReason('');
      await qc.invalidateQueries({ queryKey: ['pos-orders'] });
      await qc.invalidateQueries({ queryKey: ['pos-order', cancelOrderId] });
    } catch (err) {
      setPinError(err instanceof Error ? err.message : 'Không hủy được đơn.');
    } finally {
      setCancelling(false);
    }
  }

  return (
    <>
      <div className="head">
        <h1>Đơn hàng</h1>
        <div className="row">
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
        </div>
      </div>

      {actionError && <p role="alert" className="bad b7">{actionError}</p>}

      <div className="side">
      <div className="l">
      {listQuery.isPending ? (
        <Skeleton title="Đang tải danh sách đơn" />
      ) : listQuery.isError ? (
        <ErrorState description={listQuery.error.message} onRetry={() => void listQuery.refetch()} />
      ) : !listQuery.data.items.length ? (
        <EmptyState title="Không có đơn nào" description="Tạo đơn mới tại màn Bán hàng." actionLabel="Tạo đơn" onAction={() => void navigate('/pos')} />
      ) : (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(240px, 1fr))', gap: 14, alignItems: 'start' }}>
          {listQuery.data.items.map((o) => {
            const canConfirm = canCreate && o.status === 'PENDING' && (o.channel === 'DINE_IN' || o.paymentStatus === 'PAID');
            const canComplete = canCreate && o.status === 'READY' && o.paymentStatus === 'PAID';
            const canCollect = canPay && o.paymentStatus !== 'PAID' && o.status !== 'CANCELLED';
            return (
              <article key={o.id} className="card col g6" aria-current={o.id === selectedId ? 'true' : undefined}
                style={{ padding: 13, ...(o.id === selectedId ? { borderWidth: 2, borderColor: 'var(--color-dark)', background: 'var(--color-option-active)' } : {}) }}>
                <div className="sb">
                  <Link className="b7 underline" to={`/pos/orders/${o.id}`}>{o.code}</Link>
                  <div className="row g4">
                    <span className={`b ${o.status === 'COMPLETED' ? 'g' : 'u'}`}>{orderStatusLabel(o.status)}</span>
                    <span className={`b ${o.paymentStatus === 'PAID' ? 'g' : 'y'}`}>{paymentStatusLabel(o.paymentStatus)}</span>
                  </div>
                </div>
                <span className="sm mut">
                  {o.channel === 'DINE_IN' ? `Bàn ${o.tableCode ?? ''}` : `Mang đi #${o.queueNumber ?? '--'}`} · {formatDateTime(o.createdAt)}
                </span>
                {o.pickupAt && <span className="sm mut">Giờ lấy: {formatDateTime(o.pickupAt)}</span>}
                {o.cupName && <span className="sm mut">Tên trên ly: {o.cupName}</span>}
                <span className="b7 num">{formatVnd(o.total)}</span>
                <div className="row">
                  {canConfirm && (
                    <button type="button" className="btn s p" onClick={() => void runAction(() => posService.confirmOrder(o.id), o.id)}>
                      Xác nhận đơn
                    </button>
                  )}
                  {canComplete && (
                    <button type="button" className="btn s p" onClick={() => void runAction(() => posService.completeOrder(o.id), o.id)}>
                      Hoàn thành
                    </button>
                  )}
                  {canCollect && (
                    <button type="button" className="btn s" onClick={() => void navigate(`/pos/pay/${o.id}`)}>
                      Thu tiền
                    </button>
                  )}
                  {canCreate && o.status !== 'COMPLETED' && o.status !== 'CANCELLED' && (
                    <button type="button" className="btn s d" onClick={() => {
                      setCancelOrderId(o.id); setCancelStage('reason'); setCancelReason(''); setPinError('');
                    }}>
                      Hủy đơn
                    </button>
                  )}
                </div>
              </article>
            );
          })}
        </div>
      )}

      </div>

      {/* Chi tiết bám theo màn hình khi cuộn danh sách, nên mở đơn là thấy ngay */}
      <aside ref={detailRef} tabIndex={-1} aria-label="Chi tiết đơn" className="s col"
        style={{ position: 'sticky', top: 16, maxHeight: 'calc(100dvh - var(--topbar-height) - 32px)', overflowY: 'auto', outline: 'none' }}>
        {fromTables && <Link className="btn s" style={{ alignSelf: 'flex-start' }} to="/pos/tables">← Sơ đồ bàn</Link>}
        {selectedId === null ? (
          <p className="note">Chọn mã đơn ở danh sách bên trái để xem món, ghi chú và thao tác.</p>
        ) : detailQuery.isPending ? <Skeleton title="Đang tải chi tiết đơn" />
          : detailQuery.isError ? <ErrorState description={detailQuery.error.message} onRetry={() => void detailQuery.refetch()} />
            : detailQuery.data && <OrderItems key={detailQuery.data.id} order={detailQuery.data} canCreate={canCreate} canPay={canPay} />}
      </aside>
      </div>

      <PinDialog
        open={cancelOrderId !== null && cancelStage === 'pin'}
        requireEmployeeCode
        title="Duyệt hủy đơn"
        description="Món đã pha cần mã nhân viên và PIN quản lý có quyền ORDER_CANCEL."
        error={pinError}
        loading={cancelling}
        onCancel={() => { if (!cancelling) setCancelOrderId(null); }}
        onSubmit={(p) => void handleCancelWithPin(p)}
      />

      {cancelOrderId !== null && cancelStage === 'reason' && (
        <Modal open title={`Lý do hủy đơn #${cancelOrderId}`} onClose={() => setCancelOrderId(null)}>
          <Input label="Lý do hủy" value={cancelReason} onChange={(e) => setCancelReason(e.target.value)} />
          <button type="button" className="btn d" disabled={!cancelReason.trim()} onClick={() => setCancelStage('confirm')}>Tiếp tục hủy đơn</button>
        </Modal>
      )}
      <ConfirmDialog open={cancelOrderId !== null && cancelStage === 'confirm'} title="Xác nhận hủy đơn"
        description={`Hủy đơn #${cancelOrderId} với lý do: ${cancelReason}?`}
        variant="danger" onCancel={() => setCancelOrderId(null)} onConfirm={() => setCancelStage('pin')} />
    </>
  );
}

function OrderItems({ order, canCreate, canPay }: { order: PosOrderResponse; canCreate: boolean; canPay: boolean }) {
  const qc = useQueryClient();
  const actorId = useSession(s => s.session?.employee.id);
  const [pendingAdd, setPendingAdd] = useState(() => pendingWrites('add-items', actorId ?? 0, order.id).length > 0);
  const navigate = useNavigate();
  const [editor, setEditor] = useState<CustomerOrderItemResponse | 'add' | null>(null);
  const [quantity, setQuantity] = useState('1');
  const [note, setNote] = useState('');
  const [variantId, setVariantId] = useState('');
  const [keyword, setKeyword] = useState('');
  const [remove, setRemove] = useState<CustomerOrderItemResponse | null>(null);
  const [cancel, setCancel] = useState<CustomerOrderItemResponse | null>(null);
  const [reason, setReason] = useState('');
  const [cancelStep, setCancelStep] = useState<'reason' | 'confirm' | 'pin'>('reason');
  const active = order.status !== 'CANCELLED' && order.status !== 'COMPLETED';
  const unpaid = order.paymentStatus === 'UNPAID' || order.paymentStatus === 'FAILED';
  const editable = canCreate && active && unpaid && order.status !== 'READY';
  const canAdd = canCreate && active && (order.channel === 'DINE_IN' || (unpaid && order.status !== 'READY'));
  const products = useQuery({
    queryKey: ['menu', 'pos-add-items', keyword],
    queryFn: ({ signal }) => menuService.products({ q: keyword.trim() || undefined, size: 50 }, signal),
    enabled: editor === 'add',
  });
  const action = useMutation({
    mutationFn: (fn: () => Promise<PosOrderResponse>) => fn(),
    onSuccess: async updated => {
      setEditor(null);
      setRemove(null);
      setCancel(null);
      qc.setQueryData(['pos-order', updated.id], updated);
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['pos-order', order.id] }),
        qc.invalidateQueries({ queryKey: ['pos-orders'] }),
        qc.invalidateQueries({ queryKey: ['pos-kitchen'] }),
        qc.invalidateQueries({ queryKey: ['pos-tables'] }),
        qc.invalidateQueries({ queryKey: ['pos-invoice'] }),
        qc.invalidateQueries({ queryKey: ['pos-promotions'] }),
      ]);
      if (updated.id !== order.id) void navigate(`/pos/orders/${updated.id}`);
    },
    onError: () => {
      setRemove(null);
      void qc.invalidateQueries({ queryKey: ['pos-order', order.id] });
    },
  });
  function openEditor(item: CustomerOrderItemResponse | 'add') {
    action.reset();
    setQuantity(item === 'add' ? '1' : String(item.quantity));
    setNote(item === 'add' ? '' : item.note ?? '');
    setVariantId('');
    setEditor(item);
  }
  function cancelWithPin(payload: PinSubmitPayload) {
    if (!cancel || action.isPending) return;
    action.mutate(async () => {
      const approval = await posService.approvePin({
        employeeCode: payload.employeeCode ?? '', pin: payload.pin,
        permission: 'ORDER_CANCEL', target: `order-item:${cancel.id}`,
      });
      return posService.cancelItem(order.id, cancel.id, { reason: reason.trim(), approvalToken: approval.approvalToken });
    });
  }
  const error = action.isError ? <p role="alert" className="bad">{action.error.message}</p> : null;
  return (
    <section className="card col">
      <div className="sb">
        <h2>Chi tiết {order.code}</h2>
        <div className="row">
          {canAdd && <button type="button" className="btn" disabled={action.isPending} onClick={() => openEditor('add')}>Gọi thêm món</button>}
          {canPay && active && unpaid && <Link className="btn" to={`/pos/pay/${order.id}`}>Khách / Mã ưu đãi / Thu tiền</Link>}
          {canCreate && active && unpaid && <Link className="btn" to={`/pos/split/${order.id}`}>Tách đơn</Link>}
        </div>
      </div>
      {!editor && !cancel && error}
      {order.pickupAt && <p className="note">Giờ lấy: {formatDateTime(order.pickupAt)}</p>}
      {order.cupName && <p className="note">Tên trên ly: {order.cupName}</p>}
      {order.warnings?.length ? <p role="status" className="note y">{order.warnings.join('; ')}</p> : null}
      {!order.items.length && <p className="note">Đơn chưa có món.</p>}
      {order.items.map(item => (
        <div key={item.id} className="sb">
          <div className="col g4">
            <span>{item.quantity} × {item.productName} ({item.variantName})</span>
            <span className="mut">{item.note}</span>
            <span className="b">{kitchenStatusLabel(item.kitchenStatus)}</span>
          </div>
          <div className="row">
            <span className="num">{formatVnd(item.lineTotal)}</span>
            {editable && item.kitchenStatus === 'QUEUED' && <>
              <button type="button" className="btn" aria-label={`Sửa ${item.productName}`} disabled={action.isPending} onClick={() => openEditor(item)}>Sửa / Ghi chú</button>
              <button type="button" className="btn d" aria-label={`Xóa ${item.productName}`} disabled={action.isPending} onClick={() => { action.reset(); setRemove(item); }}>Xóa</button>
            </>}
            {canCreate && active && item.kitchenStatus !== 'CANCELLED' && item.kitchenStatus !== 'QUEUED' &&
              <button type="button" className="btn d" aria-label={`Hủy ${item.productName}`} disabled={action.isPending} onClick={() => {
                action.reset(); setReason(''); setCancelStep('reason'); setCancel(item);
              }}>Hủy món (PIN)</button>}
          </div>
        </div>
      ))}
      <Modal open={editor !== null} title={editor === 'add' ? 'Gọi thêm món' : 'Sửa món'} loading={action.isPending} onClose={() => { if (!action.isPending) setEditor(null); }}>
        <form className="col" onSubmit={e => {
          e.preventDefault();
          if (action.isPending || !editor) return;
          if (editor === 'add') action.mutate(async () => {
            if (!actorId) throw new Error('Vui lòng đăng nhập lại.');
            const items = [{ variantId: Number(variantId), quantity: Number(quantity), note, optionValueIds: [] }];
            const entry = beginPendingWrite('add-items', actorId, order.id, { items });
            setPendingAdd(true);
            const result = await posService.addItems(order.id, items, entry.key);
            completePendingWrite(entry.key);
            setPendingAdd(pendingWrites('add-items', actorId, order.id).length > 0);
            return result;
          });
          else action.mutate(() => posService.updateItem(order.id, editor.id, { quantity: Number(quantity), note }));
        }}>
          {editor === 'add' && <>
            {pendingAdd && <p role="status" className="note y">Có lần gọi món đang chờ đối soát. Nhập lại đúng nội dung để thử lại bằng khóa cũ; không gọi món thay thế trước khi đối soát.</p>}
            {order.channel === 'DINE_IN' && (!unpaid || order.status === 'READY') && <p className="note">Máy chủ sẽ tạo đơn gọi thêm cùng bàn.</p>}
            <label className="f">Tìm món<input className="in" value={keyword} onChange={e => setKeyword(e.target.value)} /></label>
            {products.isPending ? <p role="status">Đang tải thực đơn...</p>
              : products.isError ? <ErrorState description={products.error.message} onRetry={() => void products.refetch()} />
                : !products.data.items.length ? <p className="note">Không có món phù hợp.</p> : null}
            <label className="f">Món và cỡ
              <select className="in" required value={variantId} onChange={e => setVariantId(e.target.value)}>
                <option value="">Chọn món</option>
                {products.data?.items.filter(p => p.status === 'ACTIVE').flatMap(p => p.variants.map(v => (
                  <option key={v.id} value={v.id}>{p.name} · {v.name} · {formatVnd(v.price)}</option>
                )))}
              </select>
            </label>
          </>}
          <label className="f">Số lượng món<input className="in" type="number" required min="1" max="999" step="1" value={quantity} onChange={e => setQuantity(e.target.value)} /></label>
          <label className="f">Ghi chú món<input className="in" maxLength={500} value={note} onChange={e => setNote(e.target.value)} /></label>
          {error}
          <button type="submit" className="btn p" disabled={action.isPending || (editor === 'add' && !variantId)}>{editor === 'add' ? 'Thêm vào đơn' : 'Lưu món'}</button>
        </form>
      </Modal>
      <ConfirmDialog open={remove !== null} title={`Xóa ${remove?.productName ?? ''}`} description="Xóa món chưa pha khỏi đơn? Tổng tiền và ưu đãi sẽ được tính lại."
        variant="danger" loading={action.isPending} onCancel={() => { if (!action.isPending) setRemove(null); }}
        onConfirm={() => { if (remove && !action.isPending) action.mutate(() => posService.removeItem(order.id, remove.id)); }} />
      <Modal open={cancel !== null && cancelStep === 'reason'} title="Hủy món đã gửi pha chế" onClose={() => setCancel(null)}>
        <label className="f">Lý do hủy món<input className="in" maxLength={500} value={reason} onChange={e => setReason(e.target.value)} /></label>
        <button type="button" className="btn d" disabled={!reason.trim()} onClick={() => setCancelStep('confirm')}>Tiếp tục hủy món</button>
      </Modal>
      <ConfirmDialog open={cancel !== null && cancelStep === 'confirm'} title={`Hủy ${cancel?.productName ?? ''}`} description={`Lý do: ${reason}. Cần PIN quản lý để duyệt hủy món đã pha.`}
        variant="danger" onCancel={() => setCancel(null)} onConfirm={() => setCancelStep('pin')} />
      <PinDialog open={cancel !== null && cancelStep === 'pin'} requireEmployeeCode title="Duyệt hủy món"
        error={action.isError ? action.error.message : ''} loading={action.isPending}
        onCancel={() => { if (!action.isPending) setCancel(null); }} onSubmit={cancelWithPin} />
    </section>
  );
}
