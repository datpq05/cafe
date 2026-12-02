import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm, useWatch } from 'react-hook-form';
import { z } from 'zod';
import { Button, ConfirmDialog, EmptyState, ErrorState, Input, Modal, Skeleton } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import { crmService } from '../../services/admin/crm.service';
import { useSession } from '../../stores/session';
import { formatDateTime } from '../../utils/datetime';
import type { Promotion, PromotionRequest, Reward, RewardInput, Tier, TierInput } from '../../types/admin-crm';
import { formatVnd } from '../../utils/money';

export function AdminPromotionsPage() {
  const qc = useQueryClient();
  const [editId, setEditId] = useState<number | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const detail = useQuery({
    queryKey: ['admin-promotion', editId],
    queryFn: ({ signal }) => crmService.promotion(editId!, signal),
    enabled: editId !== null,
  });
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
      <div className="head"><h1>Khuyến mãi</h1><button type="button" className="btn p" onClick={() => setCreateOpen(true)}>Tạo chương trình</button></div>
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
                  <span className="sm mut">{promotionKindLabel(p.kind)}</span>
                 </td>
                 <td>{p.minOrder > 0 ? `Đơn từ ${formatVnd(p.minOrder)}` : '--'}</td>
                 <td className="r">Đã dùng {p.usedCount} lượt</td>
                 <td><span className={`b ${p.active ? 'g' : ''}`}>{p.active ? 'Đang chạy' : 'Tắt'}</span></td>
                 <td className="r">
                    <button type="button" className="btn s" onClick={() => setEditId(p.id)}>Sửa</button>
                    <button type="button" className="btn s" onClick={() => void toggle(p.id, !p.active)}>
                     {p.active ? 'Tạm dừng' : 'Bật'}
                   </button>
                 </td>
               </tr>
             ))}
           </tbody>
         </table>
       </section>}
      {editId !== null && <Modal open title="Sửa chương trình khuyến mãi" onClose={() => setEditId(null)}>
        {detail.isPending ? <Skeleton title="Đang tải khuyến mãi" /> :
          detail.isError ? <ErrorState description={detail.error.message} onRetry={() => void detail.refetch()} /> :
          <PromotionEditor key={detail.data.id} promotion={detail.data} onDone={() => setEditId(null)} />}
      </Modal>}
      {createOpen && <Modal open title="Tạo chương trình khuyến mãi" onClose={() => setCreateOpen(false)}>
        <PromotionCreate onDone={() => setCreateOpen(false)} />
      </Modal>}
    </>
  );
}

function PromotionCreate({ onDone }: { onDone: () => void }) {
  const qc = useQueryClient();
  const [validationError, setValidationError] = useState('');
  const { register, handleSubmit, control } = useForm<{
    name: string; code: string; kind: Promotion['kind']; value: number;
    minOrder: number; startsAt: string; endsAt: string; forDineIn: boolean; forTakeaway: boolean; stackable: boolean;
    buyQty: number; getQty: number; maxQty: number; maxPrice: number; productId: number; quantity: number; comboPrice: number;
  }>({ defaultValues: { kind: 'PERCENT', minOrder: 0, forDineIn: true, forTakeaway: true, stackable: false } });
  const kind = useWatch({ control, name: 'kind' });
  const mutation = useMutation({
    mutationFn: (data: PromotionRequest) => crmService.createPromotion(data),
    onSuccess: async () => { await qc.invalidateQueries({ queryKey: ['admin-promotions'] }); onDone(); },
  });
  return <form className="col" onSubmit={(e) => void handleSubmit((v) => {
    const validation = z.object({
      name: z.string().trim().min(1, 'Tên chương trình không được trống'),
      startsAt: z.string().min(1), endsAt: z.string().min(1),
    }).refine((data) => data.endsAt > data.startsAt, { message: 'Thời điểm kết thúc phải sau thời điểm bắt đầu' }).safeParse(v);
    if (!validation.success) { setValidationError(validation.error.issues[0].message); return; }
    setValidationError('');
    let rule: Record<string, unknown> = {};
    if (v.kind === 'BUY_X_GET_Y') rule = { buyQty: v.buyQty, getQty: v.getQty };
    if (v.kind === 'FREE_TOPPING') rule = { maxQty: v.maxQty };
    if (v.kind === 'FREE_DRINK') rule = { maxPrice: v.maxPrice };
    if (v.kind === 'COMBO') rule = { comboPrice: v.comboPrice, items: [{ productId: v.productId, quantity: v.quantity }] };
    mutation.mutate({
      name: validation.data.name, kind: v.kind, minOrder: v.minOrder, forDineIn: v.forDineIn, forTakeaway: v.forTakeaway,
      stackable: v.stackable, value: v.kind === 'PERCENT' || v.kind === 'FIXED' ? v.value : null,
      code: v.code.trim() || null, startsAt: `${v.startsAt}:00+07:00`, endsAt: `${v.endsAt}:00+07:00`, rule, active: true,
    });
  })(e)}>
    <label className="f">Tên chương trình<input className="in" required maxLength={200} {...register('name')} /></label>
    <label className="f">Mã khuyến mãi (không bắt buộc)<input className="in" maxLength={100} {...register('code')} /></label>
    <label className="f">Kiểu ưu đãi<select className="in" {...register('kind')}><option value="PERCENT">Giảm phần trăm</option><option value="FIXED">Giảm số tiền</option><option value="BUY_X_GET_Y">Mua X tặng Y</option><option value="FREE_TOPPING">Tặng topping</option><option value="FREE_DRINK">Tặng đồ uống</option><option value="COMBO">Combo</option></select></label>
    {(kind === 'PERCENT' || kind === 'FIXED') && <label className="f">{kind === 'PERCENT' ? 'Phần trăm giảm' : 'Số tiền giảm (đồng)'}<input className="in" type="number" min="1" max={kind === 'PERCENT' ? 100 : undefined} step="1" required {...register('value', { valueAsNumber: true })} /></label>}
    {kind === 'BUY_X_GET_Y' && <><label className="f">Số lượng mua<input className="in" type="number" min="1" step="1" required {...register('buyQty', { valueAsNumber: true })} /></label><label className="f">Số lượng tặng<input className="in" type="number" min="1" step="1" required {...register('getQty', { valueAsNumber: true })} /></label></>}
    {kind === 'FREE_TOPPING' && <label className="f">Số topping tối đa<input className="in" type="number" min="1" step="1" required {...register('maxQty', { valueAsNumber: true })} /></label>}
    {kind === 'FREE_DRINK' && <label className="f">Giá đồ uống tối đa (đồng)<input className="in" type="number" min="1" step="1" required {...register('maxPrice', { valueAsNumber: true })} /></label>}
    {kind === 'COMBO' && <><label className="f">Mã ID món trong combo<input className="in" type="number" min="1" step="1" required {...register('productId', { valueAsNumber: true })} /></label><label className="f">Số lượng món<input className="in" type="number" min="1" step="1" required {...register('quantity', { valueAsNumber: true })} /></label><label className="f">Giá combo (đồng)<input className="in" type="number" min="0" step="1" required {...register('comboPrice', { valueAsNumber: true })} /></label></>}
    <label className="f">Đơn tối thiểu (đồng)<input className="in" type="number" min="0" step="1" required {...register('minOrder', { valueAsNumber: true })} /></label>
    <label className="f">Bắt đầu (giờ Việt Nam)<input className="in" type="datetime-local" required {...register('startsAt')} /></label>
    <label className="f">Kết thúc (giờ Việt Nam)<input className="in" type="datetime-local" required {...register('endsAt')} /></label>
    <label className="f"><input type="checkbox" {...register('forDineIn')} /> Tại chỗ</label>
    <label className="f"><input type="checkbox" {...register('forTakeaway')} /> Mang đi</label>
    <label className="f"><input type="checkbox" {...register('stackable')} /> Dùng chung ưu đãi hạng</label>
    {validationError && <p role="alert">{validationError}</p>}
    {mutation.isError && <p role="alert">{mutation.error.message}</p>}
    <button type="submit" className="btn p" disabled={mutation.isPending}>Tạo chương trình</button>
  </form>;
}

function PromotionEditor({ promotion, onDone }: { promotion: Promotion; onDone: () => void }) {
  const qc = useQueryClient();
  const { register, handleSubmit } = useForm<{ name: string; minOrder: number; value: string }>({
    defaultValues: { name: promotion.name, minOrder: promotion.minOrder, value: promotion.value === null ? '' : String(promotion.value) },
  });
  const mutation = useMutation({
    mutationFn: (values: { name: string; minOrder: number; value: string }) => crmService.updatePromotion(promotion.id, {
      ...promotion, name: values.name, minOrder: values.minOrder, value: values.value === '' ? null : Number(values.value),
    }),
    onSuccess: async () => {
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['admin-promotions'] }),
        qc.invalidateQueries({ queryKey: ['admin-promotion', promotion.id] }),
      ]);
      onDone();
    },
  });
  return <form className="col" onSubmit={(e) => void handleSubmit((values) => mutation.mutate(values))(e)}>
    <label className="f">Tên chương trình<input className="in" required {...register('name')} /></label>
    <label className="f">Giá trị<input className="in" type="number" min="0" step="1" {...register('value')} /></label>
    <label className="f">Đơn tối thiểu (đồng)<input className="in" type="number" min="0" step="1" required {...register('minOrder', { valueAsNumber: true })} /></label>
    {mutation.isError && <p role="alert">{mutation.error.message}</p>}
    <button type="submit" className="btn p" disabled={mutation.isPending}>Lưu chương trình</button>
  </form>;
}

const rewardKinds: { value: RewardInput['kind']; label: string }[] = [
  { value: 'VOUCHER', label: 'Phiếu quà' },
  { value: 'DISCOUNT', label: 'Giảm giá' },
  { value: 'FREE_DRINK', label: 'Tặng đồ uống' },
  { value: 'FREE_TOPPING', label: 'Tặng topping' },
];

function LoyaltySettings() {
  const qc = useQueryClient();
  const [rewardEdit, setRewardEdit] = useState<Reward | 'new' | null>(null);
  const [deleteReward, setDeleteReward] = useState<Reward | null>(null);
  const rewards = useQuery({ queryKey: ['admin-rewards'], queryFn: ({ signal }) => crmService.rewards(signal) });
  const tiers = useQuery({ queryKey: ['admin-tiers'], queryFn: ({ signal }) => crmService.tiers(signal) });
  const remove = useMutation({
    mutationFn: crmService.deleteReward,
    onSuccess: async () => { setDeleteReward(null); await qc.invalidateQueries({ queryKey: ['admin-rewards'] }); },
  });
  return <>
    <section className="card col" aria-label="Quà đổi điểm">
      <div className="head"><h2>Quà đổi điểm</h2><button type="button" className="btn p" onClick={() => setRewardEdit('new')}>Thêm quà</button></div>
      {rewards.isPending ? <Skeleton title="Đang tải quà đổi điểm" /> :
        rewards.isError ? <ErrorState description={rewards.error.message} onRetry={() => void rewards.refetch()} /> :
        !rewards.data.length ? <EmptyState title="Chưa có quà đổi điểm" description="Thêm quà để khách đổi bằng điểm." /> :
        <div className="tw"><table className="grid-t"><thead><tr><th>Quà</th><th>Loại</th><th>Điểm</th><th>Giá trị</th><th>Thời hạn</th><th>Trạng thái</th><th>Thao tác</th></tr></thead>
          <tbody>{rewards.data.map((r) => <tr key={r.id}><td>{r.name}</td><td>{rewardKinds.find((kind) => kind.value === r.kind)?.label ?? 'Không xác định'}</td>
            <td>{r.pointsCost}</td><td>{r.value === null ? '—' : formatVnd(r.value)}</td><td>{r.validDays} ngày</td><td>{r.active ? 'Đang dùng' : 'Ngừng'}</td>
            <td><button type="button" className="btn s" aria-label={`Sửa quà ${r.name}`} onClick={() => setRewardEdit(r)}>Sửa</button>
              <button type="button" className="btn s" aria-label={`Xóa quà ${r.name}`} onClick={() => { remove.reset(); setDeleteReward(r); }}>Xóa</button></td></tr>)}</tbody></table></div>}
      {remove.isError && <p role="alert">{remove.error.message}</p>}
    </section>
    <section className="card col" aria-label="Hạng thành viên">
      <h2>Hạng thành viên</h2>
      {tiers.isPending ? <Skeleton title="Đang tải hạng thành viên" /> :
        tiers.isError ? <ErrorState description={tiers.error.message} onRetry={() => void tiers.refetch()} /> :
        !tiers.data.length ? <EmptyState title="Chưa có hạng thành viên" description="Chưa có hạng để cập nhật." /> :
        <TierEditor key={JSON.stringify(tiers.data)} tiers={tiers.data} />}
    </section>
    {rewardEdit !== null && <Modal open title={rewardEdit === 'new' ? 'Thêm quà đổi điểm' : 'Sửa quà đổi điểm'} onClose={() => setRewardEdit(null)}>
      <RewardEditor reward={rewardEdit === 'new' ? null : rewardEdit} onDone={() => setRewardEdit(null)} />
    </Modal>}
    <ConfirmDialog open={deleteReward !== null} title="Xóa quà đổi điểm?" description={remove.isError ? remove.error.message : 'Quà đã được đổi sẽ được ngừng thay vì xóa. Xác nhận tiếp tục?'}
      confirmLabel="Xác nhận xóa" variant="danger" loading={remove.isPending}
      onCancel={() => setDeleteReward(null)} onConfirm={() => { if (deleteReward) remove.mutate(deleteReward.id); }} />
  </>;
}

function RewardEditor({ reward, onDone }: { reward: Reward | null; onDone: () => void }) {
  const qc = useQueryClient();
  const [validationError, setValidationError] = useState('');
  const { register, handleSubmit, control } = useForm<{ name: string; kind: RewardInput['kind']; pointsCost: number; value: string; validDays: number; active: boolean }>({
    defaultValues: reward ? { ...reward, value: reward.value === null ? '' : String(reward.value) } :
      { name: '', kind: 'VOUCHER', pointsCost: 1, value: '', validDays: 30, active: true },
  });
  const kind = useWatch({ control, name: 'kind' });
  const mutation = useMutation({
    mutationFn: (v: RewardInput) => reward ? crmService.updateReward(reward.id, v) : crmService.createReward(v),
    onSuccess: async () => { await qc.invalidateQueries({ queryKey: ['admin-rewards'] }); onDone(); },
  });
  return <form className="col" onSubmit={(e) => void handleSubmit((v) => {
    const parsed = z.string().trim().min(1, 'Tên quà không được trống').safeParse(v.name);
    if (!parsed.success) { setValidationError(parsed.error.issues[0].message); return; }
    setValidationError('');
    mutation.mutate({ ...v, name: parsed.data, value: v.value === '' ? null : Number(v.value) });
  })(e)}>
    <label className="f">Tên quà<input className="in" required {...register('name')} /></label>
    <label className="f">Loại quà<select className="in" {...register('kind')}>{rewardKinds.map((k) => <option key={k.value} value={k.value}>{k.label}</option>)}</select></label>
    <label className="f">Điểm cần đổi<input className="in" type="number" min="1" step="1" required {...register('pointsCost', { valueAsNumber: true })} /></label>
    <label className="f">Giá trị (đồng)<input className="in" type="number" min="1" step="1" required={kind === 'VOUCHER' || kind === 'DISCOUNT'} {...register('value')} /></label>
    <label className="f">Thời hạn (ngày)<input className="in" type="number" min="1" step="1" required {...register('validDays', { valueAsNumber: true })} /></label>
    <label className="f"><input type="checkbox" {...register('active')} /> Đang hoạt động</label>
    {validationError && <p role="alert">{validationError}</p>}
    {mutation.isError && <p role="alert">{mutation.error.message}</p>}
    <button type="submit" className="btn p" disabled={mutation.isPending}>Lưu quà</button>
  </form>;
}

function TierEditor({ tiers }: { tiers: Tier[] }) {
  const qc = useQueryClient();
  const { register, handleSubmit } = useForm<{ tiers: TierInput[] }>({ defaultValues: { tiers: tiers.map(({ code, name, minSpent, discountPercent }) => ({ code, name, minSpent, discountPercent })) } });
  const mutation = useMutation({
    mutationFn: crmService.updateTiers,
    onSuccess: async () => {
      await Promise.all([qc.invalidateQueries({ queryKey: ['admin-tiers'] }), qc.invalidateQueries({ queryKey: ['admin-customers'] })]);
    },
  });
  return <form className="col" onSubmit={(e) => void handleSubmit((v) => mutation.mutate(v.tiers))(e)}>
    {tiers.map((tier, index) => <fieldset key={tier.id} className="card col"><legend>{tier.name}</legend>
      <label className="f">Tên hạng {tier.code}<input className="in" required {...register(`tiers.${index}.name`)} /></label>
      <label className="f">Chi tiêu tối thiểu {tier.code} (đồng)<input className="in" type="number" min="0" step="1" required {...register(`tiers.${index}.minSpent`, { valueAsNumber: true })} /></label>
      <label className="f">Giảm giá {tier.code} (%)<input className="in" type="number" min="0" max="100" step="1" required {...register(`tiers.${index}.discountPercent`, { valueAsNumber: true })} /></label>
      <input type="hidden" {...register(`tiers.${index}.code`)} />
    </fieldset>)}
    {mutation.isError && <p role="alert">{mutation.error.message}</p>}
    {mutation.isSuccess && <p role="status">Đã lưu hạng thành viên.</p>}
    <button type="submit" className="btn p" disabled={mutation.isPending}>Lưu hạng thành viên</button>
  </form>;
}

export function AdminCustomersPage() {
  const qc = useQueryClient();
  const [q, setQ] = useState('');
  const [adjustId, setAdjustId] = useState<number | null>(null);
  const [deltaPoints, setDeltaPoints] = useState(10);
  const [reason, setReason] = useState('');
  const [detailId, setDetailId] = useState<number | null>(null);
  const canReport = useSession((s) => s.session?.employee.permissions.includes('REPORT_VIEW') ?? false);
  const report = useQuery({
    queryKey: ['admin-customer-report'],
    queryFn: ({ signal }) => crmService.customerReport(signal),
    enabled: canReport,
  });
  const detail = useQuery({
    queryKey: ['admin-customer-detail', detailId],
    queryFn: ({ signal }) => crmService.customerDetail(detailId!, signal),
    enabled: detailId !== null,
    retry: false,
  });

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
      <LoyaltySettings />
      {canReport && (report.isPending ? <Skeleton title="Đang tải báo cáo khách hàng" /> :
        report.isError ? <ErrorState description={report.error.message} onRetry={() => void report.refetch()} /> :
        <section className="kpis" aria-label="Báo cáo khách hàng">
          <div className="kpi"><span>Tổng khách hàng</span><b>{report.data.totalCustomers}</b></div>
          <div className="kpi"><span>Khách quay lại</span><b>{report.data.returningCustomers}</b></div>
          <div className="kpi"><span>Điểm hiện có</span><b>{report.data.totalPointsBalance}</b></div>
        </section>)}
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
                    <button type="button" className="btn s" onClick={() => setDetailId(c.id)}>Chi tiết</button>
                    <button type="button" className="btn s" onClick={() => setAdjustId(c.id)}>Điều chỉnh điểm</button>
                 </td>
               </tr>
             ))}
           </tbody>
         </table>
        </section>}

      {detailId !== null && <Modal open title="Chi tiết khách hàng" onClose={() => setDetailId(null)}>
        {detail.isPending ? <Skeleton title="Đang tải chi tiết khách hàng" /> :
          detail.isError ? <ErrorState description={detail.error.message} onRetry={() => void detail.refetch()} /> :
          <div className="col">
            <h2>{detail.data.customer.fullName}</h2>
            <p>{detail.data.customer.phone ?? '--'} · {detail.data.customer.email ?? '--'}</p>
            <p>Hạng {detail.data.customer.tierName} · {detail.data.customer.pointsBalance} điểm · Đã chi {formatVnd(detail.data.customer.totalSpent)}</p>
            <h3>Đơn gần đây</h3>
            {detail.data.recentOrders.length ? detail.data.recentOrders.map((order) => <p key={order.id}>{order.code} · {formatDateTime(order.createdAt)} · {formatVnd(order.total)}</p>) : <p>Chưa có đơn hàng.</p>}
            <h3>Lịch sử điểm</h3>
            {detail.data.pointsHistory.length ? detail.data.pointsHistory.map((entry) => <p key={entry.id}>{formatDateTime(entry.createdAt)} · {entry.points} điểm · {entry.reason || entry.orderCode || '--'}</p>) : <p>Chưa có lịch sử điểm.</p>}
          </div>}
      </Modal>}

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
import { promotionKindLabel } from '../../utils/labels';
