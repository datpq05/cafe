import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate, useParams } from 'react-router';
import { Checkbox, ErrorState, Input, Skeleton } from '../../components/ui';
import { posService } from '../../services/pos.service';
import { formatVnd } from '../../utils/money';

export function SplitBillPage() {
  const { id } = useParams();
  const orderId = Number(id);
  const navigate = useNavigate();
  const qc = useQueryClient();

  const [selectedItemIds, setSelectedItemIds] = useState<number[]>([]);
  const [mergeTargetId, setMergeTargetId] = useState<number>(0);
  const [splitPeople, setSplitPeople] = useState(2);
  const [errorMsg, setErrorMsg] = useState('');

  const orderQuery = useQuery({
    queryKey: ['pos-order', orderId],
    queryFn: ({ signal }) => posService.getOrder(orderId, signal),
    enabled: Number.isSafeInteger(orderId) && orderId > 0,
  });

  const ordersQuery = useQuery({
    queryKey: ['pos-orders-mergeable'],
    queryFn: ({ signal }) => posService.listOrders({ size: 50 }, signal),
  });

  if (orderQuery.isPending) {
    return (
      <div className="mx-auto w-full max-w-lg">
        <Skeleton title="Đang tải đơn để tách/gộp" />
      </div>
    );
  }

  if (orderQuery.isError) {
    return (
      <div className="mx-auto w-full max-w-lg">
        <ErrorState description={orderQuery.error.message} onRetry={() => void orderQuery.refetch()} />
      </div>
    );
  }

  const order = orderQuery.data;
  const equalPart = splitPeople > 0 ? Math.floor(order.total / splitPeople) : order.total;

  async function handleSplit() {
    if (!selectedItemIds.length) return;
    setErrorMsg('');
    try {
      const res = await posService.splitOrder(orderId, { itemIds: selectedItemIds });
      await qc.invalidateQueries({ queryKey: ['pos-order', orderId] });
      void navigate(`/pos/pay/${res.splitOrder.id}`);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Không tách được đơn.');
    }
  }

  async function handleMerge() {
    if (!mergeTargetId) return;
    setErrorMsg('');
    try {
      await posService.mergeOrders(mergeTargetId, orderId);
      void navigate(`/pos/pay/${mergeTargetId}`);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Không gộp được đơn.');
    }
  }

  return (
    <>
      <div className="head">
        <div>
          <h1>Tách / Gộp đơn {order.code}</h1>
          <p className="mut">Tổng đơn gốc: <b className="num">{formatVnd(order.total)}</b></p>
        </div>
      </div>

      <div className="two">
        <section className="card col">
          <h2>Tách theo món</h2>
          {order.items.map((item) => (
            <Checkbox
              key={item.id}
              label={`${item.quantity} × ${item.productName} (${item.variantName}) · ${formatVnd(item.lineTotal)}`}
              checked={selectedItemIds.includes(item.id)}
              onChange={(e) => {
                const checked = e.target.checked;
                setSelectedItemIds((prev) =>
                  checked ? [...prev, item.id] : prev.filter((x) => x !== item.id),
                );
              }}
            />
          ))}
          <button type="button" className="btn a" disabled={!selectedItemIds.length} onClick={() => void handleSplit()}>
            Tách các món đã chọn sang đơn mới
          </button>
        </section>

        <div className="col">
          <section className="card col">
            <h2>Chia đều hóa đơn (nhiều lần thanh toán trên cùng đơn)</h2>
            <Input
              label="Số người chia"
              type="number"
              value={String(splitPeople)}
              onChange={(e) => setSplitPeople(Math.max(2, Number(e.target.value) || 2))}
            />
            <p>Mỗi phần ước tính: <b className="num">{formatVnd(equalPart)}</b></p>
            <button type="button" className="btn" onClick={() => void navigate(`/pos/pay/${order.id}`)}>
              Về màn thu tiền nhiều lần
            </button>
          </section>

          <section className="card col">
            <h2>Gộp đơn này vào đơn khác</h2>
            <select
              aria-label="Chọn đơn đích để gộp"
              className="in"
              value={mergeTargetId}
              onChange={(e) => setMergeTargetId(Number(e.target.value))}
            >
              <option value={0}>-- Chọn đơn đích --</option>
              {(ordersQuery.data?.items ?? [])
                .filter((o) => o.id !== order.id && o.paymentStatus === 'UNPAID' && o.status !== 'CANCELLED')
                .map((o) => <option key={o.id} value={o.id}>{o.code} · {formatVnd(o.total)}</option>)}
            </select>
            <button type="button" className="btn" disabled={!mergeTargetId} onClick={() => void handleMerge()}>
              Gộp vào đơn đã chọn
            </button>
          </section>
        </div>
      </div>

      {errorMsg && <p role="alert" className="bad b7">{errorMsg}</p>}
    </>
  );
}
