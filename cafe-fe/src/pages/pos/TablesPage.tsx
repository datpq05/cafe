import { useEffect, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { Badge, Button, Card, EmptyState, ErrorState, Input, Modal, Skeleton, Tabs } from '../../components/ui';
import { posService } from '../../services/pos.service';
import { createStompRealtimeClient, REALTIME_TOPICS } from '../../services/realtime';
import { useSession } from '../../stores/session';
import type { TableStatusResponse } from '../../types/pos';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';

export function TablesPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const token = useSession((s) => s.session?.accessToken ?? null);

  const [areaFilter, setAreaFilter] = useState('ALL');
  const [moveSource, setMoveSource] = useState<TableStatusResponse | null>(null);
  const [moveTargetId, setMoveTargetId] = useState<number>(0);
  const [reserveOpen, setReserveOpen] = useState(false);
  const [resTableId, setResTableId] = useState(0);
  const [resGuestName, setResGuestName] = useState('');
  const [resGuestPhone, setResGuestPhone] = useState('');
  const [resGuests, setResGuests] = useState(2);
  const [actionError, setActionError] = useState('');

  const tablesQuery = useQuery({
    queryKey: ['pos-tables'],
    queryFn: ({ signal }) => posService.tables(signal),
  });

  const resQuery = useQuery({
    queryKey: ['pos-reservations'],
    queryFn: ({ signal }) => posService.reservations(signal),
  });

  useEffect(() => {
    if (!token) return;
    const client = createStompRealtimeClient({ getToken: () => token });
    const unsub = client.subscribe(REALTIME_TOPICS.STAFF_TABLES, () => {
      void qc.invalidateQueries({ queryKey: ['pos-tables'] });
      void qc.invalidateQueries({ queryKey: ['pos-reservations'] });
    });
    const unsubReconnect = client.onReconnect(() => {
      void qc.invalidateQueries({ queryKey: ['pos-tables'] });
    });
    client.connect();
    return () => {
      unsub();
      unsubReconnect();
      void client.disconnect();
    };
  }, [token, qc]);

  const tables = tablesQuery.data ?? [];
  const areas = Array.from(new Set(tables.map((t) => t.area)));
  const visibleTables = areaFilter === 'ALL' ? tables : tables.filter((t) => t.area === areaFilter);

  async function handleClean(tableId: number) {
    setActionError('');
    try {
      await posService.cleanTable(tableId);
      await qc.invalidateQueries({ queryKey: ['pos-tables'] });
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Không cập nhật được bàn.');
    }
  }

  async function handleMoveTable() {
    if (!moveSource || !moveSource.orders[0] || !moveTargetId) return;
    setActionError('');
    try {
      await posService.moveTable(moveSource.orders[0].id, moveTargetId);
      setMoveSource(null);
      await qc.invalidateQueries({ queryKey: ['pos-tables'] });
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Không chuyển được bàn.');
    }
  }

  async function handleCreateReservation() {
    if (!resTableId || !resGuestName.trim()) return;
    const now = new Date();
    const startsAt = new Date(now.getTime() + 30 * 60_000).toISOString();
    const endsAt = new Date(now.getTime() + 150 * 60_000).toISOString();
    await posService.createReservation({
      tableId: resTableId,
      guestName: resGuestName.trim(),
      guestPhone: resGuestPhone.trim() || undefined,
      guests: resGuests,
      startsAt,
      endsAt,
    });
    setReserveOpen(false);
    setResGuestName('');
    setResGuestPhone('');
    await Promise.all([
      qc.invalidateQueries({ queryKey: ['pos-reservations'] }),
      qc.invalidateQueries({ queryKey: ['pos-tables'] }),
    ]);
  }

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="font-serif text-2xl font-bold">Bàn</h1>
        <Button size="sm" variant="primary" onClick={() => setReserveOpen(true)}>Đặt bàn mới</Button>
      </div>

      <Tabs
        activeId={areaFilter}
        onChange={setAreaFilter}
        items={[{ id: 'ALL', label: 'Tất cả khu vực' }, ...areas.map((a) => ({ id: a, label: a }))]}
      />

      {actionError && <p role="alert" className="text-sm text-[var(--color-danger)]">{actionError}</p>}

      {tablesQuery.isPending ? (
        <Skeleton title="Đang tải sơ đồ bàn" />
      ) : tablesQuery.isError ? (
        <ErrorState description={tablesQuery.error.message} onRetry={() => void tablesQuery.refetch()} />
      ) : !visibleTables.length ? (
        <EmptyState title="Không có bàn nào" description="Kiểm tra lại bộ lọc khu vực." />
      ) : (
        <div className="grid gap-3 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4">
          {visibleTables.map((t) => (
            <Card key={t.id}>
              <div className="grid gap-2 text-sm">
                <div className="flex items-center justify-between">
                  <span className="font-bold">Bàn {t.code}</span>
                  <Badge variant={t.state === 'AVAILABLE' ? 'success' : t.state === 'CLEANING' ? 'warning' : 'info'}>
                    {t.state}
                  </Badge>
                </div>
                <p className="text-xs text-[var(--color-muted)]">{t.area} · {t.seats} chỗ</p>
                {t.orderCount > 0 && <p className="font-semibold">Đang mở {t.orderCount} đơn · {formatVnd(t.openTotal)}</p>}
                <div className="flex flex-wrap gap-2">
                  {t.state === 'CLEANING' && (
                    <Button size="sm" variant="primary" onClick={() => void handleClean(t.id)}>Đã dọn bàn</Button>
                  )}
                  {t.orders.length > 0 && (
                    <>
                      <Button size="sm" variant="secondary" onClick={() => void navigate(`/pos/orders/${t.orders[0].id}`)}>
                        Mở đơn
                      </Button>
                      <Button size="sm" variant="ghost" onClick={() => { setMoveSource(t); setMoveTargetId(0); }}>
                        Chuyển bàn
                      </Button>
                    </>
                  )}
                </div>
              </div>
            </Card>
          ))}
        </div>
      )}

      <section className="grid gap-3">
        <h2 className="font-serif text-lg font-bold">Lịch đặt bàn</h2>
        {resQuery.isPending ? <Skeleton title="Đang tải đặt bàn" /> :
         resQuery.isError ? <ErrorState description={resQuery.error.message} onRetry={() => void resQuery.refetch()} /> :
         !resQuery.data.length ? <EmptyState title="Chưa có lịch đặt bàn" description="Bấm Đặt bàn mới để ghi nhận khách hẹn." /> :
         <div className="grid gap-2 md:grid-cols-2">
           {resQuery.data.map((r) => (
             <Card key={r.id}>
               <div className="flex items-center justify-between text-sm">
                 <div>
                   <p className="font-semibold">Bàn {r.tableCode} · {r.guestName} ({r.guests} khách)</p>
                   <p className="text-xs text-[var(--color-muted)]">{formatDateTime(r.startsAt)} · {r.status}</p>
                 </div>
                 {r.status === 'BOOKED' && (
                   <div className="flex gap-1">
                     <Button size="sm" variant="secondary" onClick={() => void posService.updateReservation(r.id, 'SEATED').then(() => qc.invalidateQueries({ queryKey: ['pos-reservations'] }))}>
                       Đã vào
                     </Button>
                     <Button size="sm" variant="ghost" onClick={() => void posService.updateReservation(r.id, 'CANCELLED').then(() => qc.invalidateQueries({ queryKey: ['pos-reservations'] }))}>
                       Hủy
                     </Button>
                   </div>
                 )}
               </div>
             </Card>
           ))}
         </div>}
      </section>

      {moveSource && (
        <Modal
          open
          title={`Chuyển bàn từ ${moveSource.code}`}
          onClose={() => setMoveSource(null)}
          footer={<Button variant="primary" disabled={!moveTargetId} onClick={() => void handleMoveTable()}>Xác nhận chuyển</Button>}
        >
          <label className="grid gap-1 text-sm font-medium">
            Bàn đích
            <select
              className="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-2"
              value={moveTargetId}
              onChange={(e) => setMoveTargetId(Number(e.target.value))}
            >
              <option value={0}>-- Chọn bàn trống --</option>
              {tables.filter((t) => t.id !== moveSource.id).map((t) => (
                <option key={t.id} value={t.id}>Bàn {t.code} ({t.state})</option>
              ))}
            </select>
          </label>
        </Modal>
      )}

      {reserveOpen && (
        <Modal
          open
          title="Đặt bàn mới"
          onClose={() => setReserveOpen(false)}
          footer={<Button variant="primary" disabled={!resTableId || !resGuestName.trim()} onClick={() => void handleCreateReservation()}>Lưu đặt bàn</Button>}
        >
          <div className="grid gap-3">
            <label className="grid gap-1 text-sm font-medium">
              Chọn bàn
              <select
                className="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-2"
                value={resTableId}
                onChange={(e) => setResTableId(Number(e.target.value))}
              >
                <option value={0}>-- Chọn bàn --</option>
                {tables.map((t) => <option key={t.id} value={t.id}>Bàn {t.code} ({t.seats} chỗ)</option>)}
              </select>
            </label>
            <Input label="Tên khách" value={resGuestName} onChange={(e) => setResGuestName(e.target.value)} />
            <Input label="SĐT khách" value={resGuestPhone} onChange={(e) => setResGuestPhone(e.target.value)} />
            <Input label="Số khách" type="number" value={String(resGuests)} onChange={(e) => setResGuests(Math.max(1, Number(e.target.value) || 1))} />
          </div>
        </Modal>
      )}
    </main>
  );
}
