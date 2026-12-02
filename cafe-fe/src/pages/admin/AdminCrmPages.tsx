import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Badge, Button, Card, EmptyState, ErrorState, Input, Modal, Skeleton } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import { formatVnd } from '../../utils/money';

export function AdminPromotionsPage() {
  const qc = useQueryClient();
  const query = useQuery({
    queryKey: ['admin-promotions'],
    queryFn: ({ signal }) => adminService.listPromotions(signal),
  });

  async function toggle(id: number, active: boolean) {
    await adminService.togglePromotion(id, active);
    await qc.invalidateQueries({ queryKey: ['admin-promotions'] });
  }

  return (
    <main className="mx-auto grid max-w-5xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Khuyến mãi</h1>
      {query.isPending ? <Skeleton title="Đang tải khuyến mãi" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có chương trình khuyến mãi" description="Tạo mới chương trình giảm giá tại đây." /> :
       <div className="grid gap-3 md:grid-cols-2">
         {query.data.map((p) => (
           <Card key={p.id}>
             <div className="flex items-center justify-between gap-2 text-sm">
               <div>
                 <p className="font-bold">{p.name} {p.code ? `(${p.code})` : ''}</p>
                 <p className="text-xs text-[var(--color-muted)]">{p.kind} · Đã dùng {p.usedCount} lượt</p>
               </div>
               <div className="flex items-center gap-2">
                 <Badge variant={p.active ? 'success' : 'neutral'}>{p.active ? 'Đang chạy' : 'Tắt'}</Badge>
                 <Button size="sm" variant="secondary" onClick={() => void toggle(p.id, !p.active)}>
                   {p.active ? 'Tạm dừng' : 'Bật'}
                 </Button>
               </div>
             </div>
           </Card>
         ))}
       </div>}
    </main>
  );
}

export function AdminCustomersPage() {
  const qc = useQueryClient();
  const [q, setQ] = useState('');
  const [adjustId, setAdjustId] = useState<number | null>(null);
  const [deltaPoints, setDeltaPoints] = useState(10);
  const [reason, setReason] = useState('');

  const query = useQuery({
    queryKey: ['admin-customers', q],
    queryFn: ({ signal }) => adminService.listCustomers(q.trim() || undefined, signal),
  });

  async function handleAdjust() {
    if (!adjustId || !reason.trim()) return;
    await adminService.adjustCustomerPoints(adjustId, deltaPoints, reason.trim());
    setAdjustId(null);
    setReason('');
    await qc.invalidateQueries({ queryKey: ['admin-customers'] });
  }

  return (
    <main className="mx-auto grid max-w-5xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Khách hàng</h1>
      <Input label="Tìm theo tên hoặc số điện thoại" value={q} onChange={(e) => setQ(e.target.value)} />
      {query.isPending ? <Skeleton title="Đang tải khách hàng" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Không tìm thấy khách hàng" description="Thử đổi từ khóa tìm kiếm." /> :
       <div className="grid gap-2">
         {query.data.map((c) => (
           <Card key={c.id}>
             <div className="flex items-center justify-between text-sm">
               <div>
                 <p className="font-bold">{c.fullName} ({c.phone ?? '--'})</p>
                 <p className="text-xs text-[var(--color-muted)]">{c.tierName} · {c.pointsBalance} điểm · Chi tiêu: {formatVnd(c.totalSpent)}</p>
               </div>
               <Button size="sm" variant="secondary" onClick={() => setAdjustId(c.id)}>Điều chỉnh điểm</Button>
             </div>
           </Card>
         ))}
       </div>}

      {adjustId !== null && (
        <Modal
          open
          title="Điều chỉnh điểm khách hàng"
          onClose={() => setAdjustId(null)}
          footer={<Button variant="primary" disabled={!reason.trim()} onClick={() => void handleAdjust()}>Xác nhận</Button>}
        >
          <div className="grid gap-3">
            <Input label="Số điểm (+/-)" type="number" value={String(deltaPoints)} onChange={(e) => setDeltaPoints(Number(e.target.value) || 0)} />
            <Input label="Lý do điều chỉnh" value={reason} onChange={(e) => setReason(e.target.value)} />
          </div>
        </Modal>
      )}
    </main>
  );
}
