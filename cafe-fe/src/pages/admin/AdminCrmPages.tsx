import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Button, EmptyState, ErrorState, Input, Modal, Skeleton } from '../../components/ui';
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
    <>
      <div className="head"><h1>Khuyến mãi</h1></div>
      {query.isPending ? <Skeleton title="Đang tải khuyến mãi" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có chương trình khuyến mãi" description="Tạo mới chương trình giảm giá tại đây." /> :
       <section className="card tw">
         <table className="grid-t">
           <thead>
             <tr>
               <th>Chương trình</th>
               <th>Điều kiện</th>
               <th className="r">Đã dùng</th>
               <th>Trạng thái</th>
               <th><span className="sr-only">Thao tác</span></th>
             </tr>
           </thead>
           <tbody>
             {query.data.map((p) => (
               <tr key={p.id}>
                 <td>
                   <b>{p.name} {p.code ? `(${p.code})` : ''}</b>
                   <br />
                   <span className="sm mut">{p.kind}</span>
                 </td>
                 <td>{p.minOrder > 0 ? `Đơn từ ${formatVnd(p.minOrder)}` : '--'}</td>
                 <td className="r">Đã dùng {p.usedCount} lượt</td>
                 <td><span className={`b ${p.active ? 'g' : ''}`}>{p.active ? 'Đang chạy' : 'Tắt'}</span></td>
                 <td className="r">
                   <button type="button" className="btn s" onClick={() => void toggle(p.id, !p.active)}>
                     {p.active ? 'Tạm dừng' : 'Bật'}
                   </button>
                 </td>
               </tr>
             ))}
           </tbody>
         </table>
       </section>}
    </>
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
    <>
      <div className="head">
        <h1>Khách hàng</h1>
        <div className="row">
          <Input label="Tìm theo tên hoặc số điện thoại" value={q} onChange={(e) => setQ(e.target.value)} />
        </div>
      </div>
      {query.isPending ? <Skeleton title="Đang tải khách hàng" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Không tìm thấy khách hàng" description="Thử đổi từ khóa tìm kiếm." /> :
       <section className="card tw">
         <table className="grid-t">
           <thead>
             <tr>
               <th>Khách</th>
               <th>Hạng</th>
               <th className="r">Điểm</th>
               <th className="r">Đã chi</th>
               <th><span className="sr-only">Thao tác</span></th>
             </tr>
           </thead>
           <tbody>
             {query.data.map((c) => (
               <tr key={c.id}>
                 <td><b>{c.fullName} ({c.phone ?? '--'})</b></td>
                 <td><span className="b">{c.tierName}</span></td>
                 <td className="r">{c.pointsBalance} điểm</td>
                 <td className="r">Chi tiêu: {formatVnd(c.totalSpent)}</td>
                 <td className="r">
                   <button type="button" className="btn s" onClick={() => setAdjustId(c.id)}>Điều chỉnh điểm</button>
                 </td>
               </tr>
             ))}
           </tbody>
         </table>
       </section>}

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
    </>
  );
}
