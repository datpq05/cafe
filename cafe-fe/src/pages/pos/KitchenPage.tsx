import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle } from 'lucide-react';
import { EmptyState, ErrorState, Skeleton, Switch, Tabs } from '../../components/ui';
import { posService } from '../../services/pos.service';
import { createStompRealtimeClient, REALTIME_TOPICS } from '../../services/realtime';
import { useSession } from '../../stores/session';
import { formatDateTime, formatTime } from '../../utils/datetime';
import { kitchenStatusLabel } from '../../utils/labels';

export function KitchenPage() {
  const qc = useQueryClient();
  const token = useSession((s) => s.session?.accessToken ?? null);
  const canUpdate = useSession((s) => s.session?.employee.permissions.includes('KITCHEN_UPDATE') ?? false);
  const [station, setStation] = useState<'ALL' | 'BAR' | 'BAKERY'>('ALL');
  const [soundEnabled, setSoundEnabled] = useState(true);
  const [actionError, setActionError] = useState('');

  const query = useQuery({
    queryKey: ['pos-kitchen', station],
    queryFn: ({ signal }) => posService.kitchenQueue(station, signal),
  });
  const startItem = useMutation({
    mutationFn: ({ orderId, itemId }: { orderId: number; itemId: number }) => posService.startKitchenItem(orderId, itemId),
    onSuccess: async () => {
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['pos-kitchen'] }),
        qc.invalidateQueries({ queryKey: ['pos-order'] }),
        qc.invalidateQueries({ queryKey: ['pos-orders'] }),
      ]);
    },
    onError: error => {
      setActionError(error.message);
      void qc.invalidateQueries({ queryKey: ['pos-kitchen'] });
    },
  });

  useEffect(() => {
    if (!token) return;
    const client = createStompRealtimeClient({ getToken: () => token });
    const unsub = client.subscribe(REALTIME_TOPICS.STAFF_KITCHEN, () => {
      void qc.invalidateQueries({ queryKey: ['pos-kitchen'] });
    });
    const unsubReconnect = client.onReconnect(() => {
      void qc.invalidateQueries({ queryKey: ['pos-kitchen'] });
    });
    client.connect();
    return () => {
      unsub();
      unsubReconnect();
      void client.disconnect();
    };
  }, [token, qc]);

  async function handleStart(orderId: number) {
    setActionError('');
    try {
      await posService.startKitchenOrder(orderId);
      await qc.invalidateQueries({ queryKey: ['pos-kitchen'] });
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Không bắt đầu pha được.');
    }
  }

  async function handleReady(orderId: number) {
    setActionError('');
    try {
      await posService.readyKitchenOrder(orderId);
      await qc.invalidateQueries({ queryKey: ['pos-kitchen'] });
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Không báo xong được.');
    }
  }

  const activeTickets = (query.data ?? []).filter((ticket) =>
    ticket.items.some((i) => i.kitchenStatus === 'QUEUED' || i.kitchenStatus === 'PREPARING'),
  );

  return (
    <>
      <div className="head">
        <div>
          <h1>Pha chế (KDS)</h1>
          <p className="mut">Đơn quá giờ được đẩy lên đầu</p>
        </div>
        <div className="row">
          <Tabs
            activeId={station}
            onChange={(v) => setStation(v as 'ALL' | 'BAR' | 'BAKERY')}
            items={[
              { id: 'ALL', label: 'Tất cả quầy' },
              { id: 'BAR', label: 'Quầy BAR' },
              { id: 'BAKERY', label: 'Quầy BÁNH' },
            ]}
          />
          <Switch label="Âm báo đơn mới" checked={soundEnabled} onChange={setSoundEnabled} />
        </div>
      </div>

      {actionError && <p role="alert" className="bad b7">{actionError}</p>}

      {query.isPending ? (
        <Skeleton title="Đang tải hàng chờ pha chế" />
      ) : query.isError ? (
        <ErrorState description={query.error.message} onRetry={() => void query.refetch()} />
      ) : !activeTickets.length ? (
        <EmptyState title="Không có đơn cần pha" description="Đơn mới xác nhận sẽ tự động hiện tại đây." />
      ) : (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(290px, 1fr))', gap: 14 }}>
          {activeTickets.map((ticket) => {
            const hasQueued = ticket.items.some((i) => i.kitchenStatus === 'QUEUED');
            const hasPreparing = ticket.items.some((i) => i.kitchenStatus === 'PREPARING');
            return (
              <article
                key={ticket.orderId}
                className="card col"
                style={{ borderWidth: 2, borderColor: ticket.overdue ? 'var(--color-danger)' : undefined }}
              >
                <div className="sb">
                  <b style={{ fontSize: 20 }}>
                    {ticket.code} · {ticket.channel === 'DINE_IN' ? `Bàn ${ticket.tableCode ?? ''}` : `Số #${ticket.queueNumber ?? '--'}`}
                  </b>
                  {ticket.overdue ? (
                    <span className="b r">
                      <AlertTriangle size={14} className="inline align-text-bottom" aria-hidden="true" /> Quá giờ
                    </span>
                  ) : (
                    <span className="b u">{formatTime(ticket.createdAt)}</span>
                  )}
                </div>
                {ticket.pickupAt && <p className="note">Giờ lấy: {formatDateTime(ticket.pickupAt)}</p>}
                {ticket.cupName && <p className="note">Tên trên ly: {ticket.cupName}</p>}
                <ul className="col g6" style={{ margin: 0, padding: 0, listStyle: 'none' }}>
                  {ticket.items.map((item) => (
                    <li key={item.id} className="sb" style={{ fontWeight: 600 }}>
                      <span>
                        {item.quantity} × {item.productName} ({item.variantName})
                        {item.options ? ` · ${item.options}` : ''}
                        {item.note ? ` · ${item.note}` : ''}
                      </span>
                      <span className="b">{kitchenStatusLabel(item.kitchenStatus)}</span>
                      {canUpdate && item.kitchenStatus === 'QUEUED' && (
                        <button type="button" className="btn" aria-label={`Pha ${item.productName}`} disabled={startItem.isPending} onClick={() => {
                          setActionError('');
                          startItem.mutate({ orderId: ticket.orderId, itemId: item.id });
                        }}>Pha món này</button>
                      )}
                    </li>
                  ))}
                </ul>
                <div className="row">
                  {canUpdate && hasQueued && (
                    <button type="button" className="btn p grow" onClick={() => void handleStart(ticket.orderId)}>
                      Bắt đầu pha
                    </button>
                  )}
                  {canUpdate && hasPreparing && (
                    <button type="button" className="btn a grow" onClick={() => void handleReady(ticket.orderId)}>
                      Báo xong
                    </button>
                  )}
                </div>
              </article>
            );
          })}
        </div>
      )}
    </>
  );
}
