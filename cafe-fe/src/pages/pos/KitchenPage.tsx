import { useEffect, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle } from 'lucide-react';
import { Badge, Button, Card, EmptyState, ErrorState, Skeleton, Switch, Tabs } from '../../components/ui';
import { posService } from '../../services/pos.service';
import { createStompRealtimeClient, REALTIME_TOPICS } from '../../services/realtime';
import { useSession } from '../../stores/session';
import { formatTime } from '../../utils/datetime';

export function KitchenPage() {
  const qc = useQueryClient();
  const token = useSession((s) => s.session?.accessToken ?? null);
  const [station, setStation] = useState<'ALL' | 'BAR' | 'BAKERY'>('ALL');
  const [soundEnabled, setSoundEnabled] = useState(true);
  const [actionError, setActionError] = useState('');

  const query = useQuery({
    queryKey: ['pos-kitchen', station],
    queryFn: ({ signal }) => posService.kitchenQueue(station, signal),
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

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="font-serif text-2xl font-bold">Pha chế (KDS)</h1>
        <Switch label="Âm báo đơn mới" checked={soundEnabled} onChange={setSoundEnabled} />
      </div>

      <Tabs
        activeId={station}
        onChange={(v) => setStation(v as 'ALL' | 'BAR' | 'BAKERY')}
        items={[
          { id: 'ALL', label: 'Tất cả quầy' },
          { id: 'BAR', label: 'Quầy BAR' },
          { id: 'BAKERY', label: 'Quầy BÁNH' },
        ]}
      />

      {actionError && <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">{actionError}</p>}

      {query.isPending ? (
        <Skeleton title="Đang tải hàng chờ pha chế" />
      ) : query.isError ? (
        <ErrorState description={query.error.message} onRetry={() => void query.refetch()} />
      ) : !query.data.length ? (
        <EmptyState title="Không có đơn cần pha" description="Đơn mới xác nhận sẽ tự động hiện tại đây." />
      ) : (
        <div className="grid gap-3 md:grid-cols-2 lg:grid-cols-3">
          {query.data.map((ticket) => {
            const hasQueued = ticket.items.some((i) => i.kitchenStatus === 'QUEUED');
            const hasPreparing = ticket.items.some((i) => i.kitchenStatus === 'PREPARING');
            return (
              <Card key={ticket.orderId}>
                <div className="grid gap-2">
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-bold">
                      {ticket.code} · {ticket.channel === 'DINE_IN' ? `Bàn ${ticket.tableCode ?? ''}` : `Số #${ticket.queueNumber ?? '--'}`}
                    </span>
                    {ticket.overdue ? (
                      <Badge variant="danger" icon={<AlertTriangle size={14} />}>
                        Quá giờ
                      </Badge>
                    ) : (
                      <Badge variant="info">{formatTime(ticket.createdAt)}</Badge>
                    )}
                  </div>
                  <ul className="grid gap-1 text-sm">
                    {ticket.items.map((item) => (
                      <li key={item.id} className="flex items-center justify-between">
                        <span>
                          {item.quantity} × {item.productName} ({item.variantName})
                          {item.note ? ` · ${item.note}` : ''}
                        </span>
                        <Badge variant="neutral">{item.kitchenStatus}</Badge>
                      </li>
                    ))}
                  </ul>
                  <div className="flex gap-2 pt-2">
                    {hasQueued && (
                      <Button size="sm" variant="primary" onClick={() => void handleStart(ticket.orderId)}>
                        Bắt đầu pha
                      </Button>
                    )}
                    {hasPreparing && (
                      <Button size="sm" variant="secondary" onClick={() => void handleReady(ticket.orderId)}>
                        Báo xong
                      </Button>
                    )}
                  </div>
                </div>
              </Card>
            );
          })}
        </div>
      )}
    </main>
  );
}
