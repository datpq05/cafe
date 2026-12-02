import { useEffect, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { Button, EmptyState, ErrorState, Input, Modal, Skeleton } from '../../components/ui';
import { posService } from '../../services/pos.service';
import { createStompRealtimeClient, REALTIME_TOPICS } from '../../services/realtime';
import { useSession } from '../../stores/session';
import type { TableStatusResponse } from '../../types/pos';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';
import { reservationStatusLabel, tableStatusLabel } from '../../utils/labels';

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
    <>
      <div className="head">
        <div>
          <h1>Bàn</h1>
          <p className="mut">{tables.length} bàn, {tables.filter((t) => t.orderCount > 0).length} đang dùng</p>
        </div>
        <div className="row">
          <div className="seg" role="group" aria-label="Khu vực">
            {[{ id: 'ALL', label: 'Tất cả khu vực' }, ...areas.map((a) => ({ id: a, label: a }))].map((it) => (
              <button key={it.id} type="button" aria-pressed={areaFilter === it.id} onClick={() => setAreaFilter(it.id)}>{it.label}</button>
            ))}
          </div>
          <button type="button" className="btn a" onClick={() => setReserveOpen(true)}>Đặt bàn mới</button>
        </div>
      </div>

      {actionError && <p role="alert" className="bad">{actionError}</p>}

      {tablesQuery.isPending ? (
        <Skeleton title="Đang tải sơ đồ bàn" />
      ) : tablesQuery.isError ? (
        <ErrorState description={tablesQuery.error.message} onRetry={() => void tablesQuery.refetch()} />
      ) : !visibleTables.length ? (
        <EmptyState title="Không có bàn nào" description="Kiểm tra lại bộ lọc khu vực." />
      ) : (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(200px, 1fr))', gap: 12 }}>
          {visibleTables.map((t) => (
            <div key={t.id} className={`tbl ${t.orderCount > 0 ? 'o' : t.state === 'CLEANING' ? 'c' : ''}`}>
              <span className="sb" style={{ width: '100%' }}>
                <b style={{ fontSize: 18 }}>Bàn {t.code}</b>
                <span className="b">{tableStatusLabel(t.state)}</span>
              </span>
              <span>
                <span className="sm">{t.area} · {t.seats} chỗ</span>
                {t.orderCount > 0 && <><br /><b>Đang mở {t.orderCount} đơn · {formatVnd(t.openTotal)}</b></>}
              </span>
              <span className="row g6" style={{ flexWrap: 'wrap' }}>
                {t.state === 'CLEANING' && (
                  <button type="button" className="btn s" onClick={() => void handleClean(t.id)}>Đã dọn bàn</button>
                )}
                {t.orders.length > 0 && (
                  <>
                    <button type="button" className="btn s" onClick={() => void navigate(`/pos/orders/${t.orders[0].id}`, { state: { from: 'tables' } })}>Mở đơn</button>
                    <button type="button" className="btn s" onClick={() => { setMoveSource(t); setMoveTargetId(0); }}>Chuyển bàn</button>
                  </>
                )}
              </span>
            </div>
          ))}
        </div>
      )}

      <section className="card col">
        <h2>Lịch đặt bàn</h2>
        {resQuery.isPending ? <Skeleton title="Đang tải đặt bàn" /> :
         resQuery.isError ? <ErrorState description={resQuery.error.message} onRetry={() => void resQuery.refetch()} /> :
         !resQuery.data.length ? <EmptyState title="Chưa có lịch đặt bàn" description="Bấm Đặt bàn mới để ghi nhận khách hẹn." /> :
         resQuery.data.map((r) => (
           <div key={r.id} className="sb" style={{ padding: '9px 0', borderBottom: '1px solid var(--color-border)' }}>
             <div>
               <div className="b7">Bàn {r.tableCode} · {r.guestName} ({r.guests} khách)</div>
               <div className="sm mut">{formatDateTime(r.startsAt)} · {reservationStatusLabel(r.status)}</div>
             </div>
             {r.status === 'BOOKED' && (
               <div className="row g6">
                 <button type="button" className="btn s" onClick={() => void posService.updateReservation(r.id, 'SEATED').then(() => qc.invalidateQueries({ queryKey: ['pos-reservations'] }))}>Đã vào</button>
                 <button type="button" className="btn s" onClick={() => void posService.updateReservation(r.id, 'CANCELLED').then(() => qc.invalidateQueries({ queryKey: ['pos-reservations'] }))}>Hủy</button>
               </div>
             )}
           </div>
         ))}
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
                <option key={t.id} value={t.id}>Bàn {t.code} ({tableStatusLabel(t.state)})</option>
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
    </>
  );
}
