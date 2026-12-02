import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useSearchParams } from 'react-router';
import { Badge, Button, Card, ConfirmDialog, EmptyState, ErrorState, Input, Modal, MoneyInput, Pagination, Skeleton, Toast } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import { posService } from '../../services/pos.service';
import type { CashDirection, CashFund } from '../../types/admin';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';

export function AdminCashbookPage() {
  const qc = useQueryClient();
  const [createOpen, setCreateOpen] = useState(false);
  const [fund, setFund] = useState<CashFund>('BANK');
  const [direction, setDirection] = useState<CashDirection>('OUT');
  const [categoryCode, setCategoryCode] = useState('UTILITIES');
  const [amount, setAmount] = useState(100_000);
  const [note, setNote] = useState('');
  const [reverseId, setReverseId] = useState<number | null>(null);
  const [notice, setNotice] = useState('');

  const fundsQuery = useQuery({
    queryKey: ['admin-funds'],
    queryFn: ({ signal }) => adminService.fundBalances(signal),
  });
  const txQuery = useQuery({
    queryKey: ['admin-cash-tx'],
    queryFn: ({ signal }) => adminService.listCashTransactions({ size: 50 }, signal),
  });

  async function handleCreate() {
    if (!note.trim()) return;
    await adminService.createCashTransaction({ fund, direction, categoryCode, amount, note: note.trim() });
    setCreateOpen(false);
    setNote('');
    setNotice('Đã lập phiếu thu chi.');
    await Promise.all([
      qc.invalidateQueries({ queryKey: ['admin-cash-tx'] }),
      qc.invalidateQueries({ queryKey: ['admin-funds'] }),
    ]);
  }

  async function handleReverse(id: number) {
    await adminService.reverseCashTransaction(id, 'Đảo phiếu sai');
    setReverseId(null);
    setNotice('Đã lập phiếu đảo.');
    await Promise.all([
      qc.invalidateQueries({ queryKey: ['admin-cash-tx'] }),
      qc.invalidateQueries({ queryKey: ['admin-funds'] }),
    ]);
  }

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <div className="flex items-center justify-between">
        <h1 className="font-serif text-2xl font-bold">Thu chi</h1>
        <Button variant="primary" onClick={() => setCreateOpen(true)}>Lập phiếu thu chi</Button>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}

      {fundsQuery.data && (
        <div className="grid gap-3 sm:grid-cols-2">
          {fundsQuery.data.map((f) => (
            <Card key={f.fund}>
              <p className="text-xs text-[var(--color-muted)]">Quỹ {f.fund}</p>
              <p className="text-xl font-bold">{formatVnd(f.balance)}</p>
            </Card>
          ))}
        </div>
      )}

      {txQuery.isPending ? <Skeleton title="Đang tải sổ thu chi" /> :
       txQuery.isError ? <ErrorState description={txQuery.error.message} onRetry={() => void txQuery.refetch()} /> :
       !txQuery.data.items.length ? <EmptyState title="Chưa có phiếu thu chi" description="Lập phiếu mới để theo dõi dòng tiền." /> :
       <div className="grid gap-2">
         {txQuery.data.items.map((t) => (
           <Card key={t.id}>
             <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
               <div>
                 <p className="font-bold">{t.code} · {t.categoryName} ({t.fund} / {t.direction})</p>
                 <p className="text-xs text-[var(--color-muted)]">{t.note} · {formatDateTime(t.createdAt)}</p>
               </div>
               <div className="flex items-center gap-2">
                 <span className="font-bold">{t.direction === 'IN' ? '+' : '-'}{formatVnd(t.amount)}</span>
                 {t.reversesId && <Badge variant="warning">Phiếu đảo</Badge>}
                 {t.reversed && <Badge variant="neutral">Đã bị đảo</Badge>}
                 {!t.reversesId && !t.reversed && (
                   <Button size="sm" variant="secondary" onClick={() => setReverseId(t.id)}>Đảo phiếu</Button>
                 )}
               </div>
             </div>
           </Card>
         ))}
       </div>}

      {createOpen && (
        <Modal
          open
          title="Lập phiếu thu chi"
          onClose={() => setCreateOpen(false)}
          footer={<Button variant="primary" disabled={!note.trim()} onClick={() => void handleCreate()}>Lưu phiếu</Button>}
        >
          <div className="grid gap-3 text-sm">
            <select aria-label="Quỹ" className="rounded border border-[var(--color-border)] bg-[var(--color-card)] p-2" value={fund} onChange={(e) => setFund(e.target.value as CashFund)}>
              <option value="BANK">BANK</option>
              <option value="CASH">CASH</option>
            </select>
            <select aria-label="Loại" className="rounded border border-[var(--color-border)] bg-[var(--color-card)] p-2" value={direction} onChange={(e) => setDirection(e.target.value as CashDirection)}>
              <option value="OUT">Chi (OUT)</option>
              <option value="IN">Thu (IN)</option>
            </select>
            <Input label="Mã nhóm chi phí" value={categoryCode} onChange={(e) => setCategoryCode(e.target.value)} />
            <MoneyInput label="Số tiền" value={amount} onChange={setAmount} />
            <Input label="Diễn giải" value={note} onChange={(e) => setNote(e.target.value)} />
          </div>
        </Modal>
      )}

      <ConfirmDialog
        open={reverseId !== null}
        title="Đảo phiếu thu chi?"
        description="Hệ thống sẽ tạo thêm một phiếu ngược chiều (chỉ đảo được một lần) để bù trừ."
        confirmLabel="Xác nhận đảo"
        cancelLabel="Hủy"
        onConfirm={() => reverseId !== null && void handleReverse(reverseId)}
        onCancel={() => setReverseId(null)}
      />
    </main>
  );
}

export function AdminCashShiftsPage() {
  const qc = useQueryClient();
  const [approveId, setApproveId] = useState<number | null>(null);
  const query = useQuery({
    queryKey: ['admin-cash-shifts'],
    queryFn: ({ signal }) => adminService.listAdminCashShifts(signal),
  });

  async function handleApprove(id: number) {
    await posService.approveCashShift(id);
    setApproveId(null);
    await qc.invalidateQueries({ queryKey: ['admin-cash-shifts'] });
  }

  return (
    <main className="mx-auto grid max-w-5xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Ca két</h1>
      {query.isPending ? <Skeleton title="Đang tải danh sách ca két" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có ca két" description="Chưa phát sinh ca két nào." /> :
       <div className="grid gap-2">
         {query.data.map((s) => (
           <Card key={s.id}>
             <div className="flex items-center justify-between text-sm">
               <div>
                 <p className="font-bold">{s.register} · Mở bởi {s.openedByName}</p>
                 <p className="text-xs text-[var(--color-muted)]">
                   Phải có: {formatVnd(s.expectedCash)} {s.countedCash !== null ? `· Thực đếm: ${formatVnd(s.countedCash)}` : ''}
                 </p>
               </div>
               <div className="flex items-center gap-2">
                 <Badge variant={s.status === 'APPROVED' ? 'success' : 'warning'}>{s.status}</Badge>
                 {s.status === 'CLOSED' && (
                   <Button size="sm" variant="primary" onClick={() => setApproveId(s.id)}>Duyệt ca</Button>
                 )}
               </div>
             </div>
           </Card>
         ))}
       </div>}
      <ConfirmDialog
        open={approveId !== null}
        title="Duyệt chốt ca két?"
        description="Xác nhận số tiền bàn giao và đóng duyệt ca két."
        confirmLabel="Duyệt"
        cancelLabel="Hủy"
        onConfirm={() => approveId !== null && void handleApprove(approveId)}
        onCancel={() => setApproveId(null)}
      />
    </main>
  );
}

export function AdminEInvoicesPage() {
  const qc = useQueryClient();
  const [retryId, setRetryId] = useState<number | null>(null);
  const [taxCode, setTaxCode] = useState('');
  const [notice, setNotice] = useState('');

  const query = useQuery({
    queryKey: ['admin-einvoices'],
    queryFn: ({ signal }) => adminService.listEInvoices({ size: 50 }, signal),
  });

  return (
    <main className="mx-auto grid max-w-5xl gap-4 p-4">
      <div className="flex items-center gap-2">
        <h1 className="font-serif text-2xl font-bold">Hóa đơn điện tử</h1>
        <Badge variant="warning">Mô phỏng</Badge>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {query.isPending ? <Skeleton title="Đang tải hóa đơn điện tử" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.items.length ? <EmptyState title="Chưa có hóa đơn điện tử" description="Yêu cầu xuất hóa đơn từ đơn đã thanh toán." /> :
       <div className="grid gap-2">
         {query.data.items.map((inv) => (
           <Card key={inv.id}>
             <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
               <div>
                 <p className="font-bold">
                   {inv.invoiceNumber ?? `Yêu cầu #${inv.id}`} · <Badge variant="warning">{inv.label || 'Mô phỏng'}</Badge>
                 </p>
                 <p className="text-xs text-[var(--color-muted)]">
                   Đơn #{inv.orderId} · MST: {inv.buyerTaxCode ?? '--'} · {formatVnd(inv.amount)}
                 </p>
                 {inv.errorMessage && <p className="text-xs text-[var(--color-danger)]">{inv.errorMessage}</p>}
               </div>
               <div className="flex items-center gap-2">
                 <Badge variant={inv.status === 'ISSUED' ? 'success' : inv.status === 'ERROR' ? 'danger' : 'info'}>{inv.status}</Badge>
                 {inv.status === 'ERROR' && (
                   <Button size="sm" variant="primary" onClick={() => { setRetryId(inv.id); setTaxCode(inv.buyerTaxCode ?? ''); }}>
                     Sửa MST & Gửi lại
                   </Button>
                 )}
                 {inv.status === 'ISSUED' && (
                   <Button size="sm" variant="secondary" onClick={() => void adminService.adjustEInvoice(inv.id).then(() => { setNotice('Đã lập hóa đơn điều chỉnh (Mô phỏng).'); return qc.invalidateQueries({ queryKey: ['admin-einvoices'] }); })}>
                     Lập điều chỉnh
                   </Button>
                 )}
               </div>
             </div>
           </Card>
         ))}
       </div>}

      {retryId !== null && (
        <Modal
          open
          title="Sửa mã số thuế và gửi lại (Mô phỏng)"
          onClose={() => setRetryId(null)}
          footer={<Button variant="primary" onClick={() => void adminService.retryEInvoice(retryId, taxCode).then(() => { setRetryId(null); setNotice('Đã đưa về hàng chờ phát hành.'); return qc.invalidateQueries({ queryKey: ['admin-einvoices'] }); })}>Gửi lại</Button>}
        >
          <Input label="Mã số thuế (10 hoặc 13 chữ số)" value={taxCode} onChange={(e) => setTaxCode(e.target.value)} />
        </Modal>
      )}
    </main>
  );
}

export function AdminAuditLogsPage() {
  const [params, setParams] = useSearchParams();
  const module = params.get('module') ?? '';
  const page = Math.max(0, Number(params.get('page')) || 0);

  const query = useQuery({
    queryKey: ['admin-audit-logs', module, page],
    queryFn: ({ signal }) => adminService.listAuditLogs({ module: module || undefined, page, size: 20 }, signal),
  });

  function update(key: string, val: string) {
    const next = new URLSearchParams(params);
    if (key !== 'page') next.delete('page');
    if (val) next.set(key, val);
    else next.delete(key);
    setParams(next);
  }

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Nhật ký</h1>
      <Input label="Lọc theo phân hệ (module)" value={module} onChange={(e) => update('module', e.target.value)} placeholder="VD: settings, products, orders" />
      {query.isPending ? <Skeleton title="Đang tải nhật ký" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.items.length ? <EmptyState title="Không có bản ghi nhật ký" description="Thử xóa bộ lọc phân hệ." /> :
       <>
         <div className="grid gap-2">
           {query.data.items.map((l) => (
             <Card key={l.id}>
               <div className="text-xs">
                 <p className="font-bold">{l.action} · {l.module} #{l.recordId ?? ''} ({l.employeeName ?? 'Hệ thống'})</p>
                 <p className="text-[var(--color-muted)]">{formatDateTime(l.createdAt)}</p>
               </div>
             </Card>
           ))}
         </div>
         <Pagination page={query.data.page} size={query.data.size} total={query.data.total} onPageChange={(p) => update('page', String(p))} />
       </>}
    </main>
  );
}

export function AdminSettingsPage() {
  const qc = useQueryClient();
  const [draft, setDraft] = useState<Record<string, string>>({});
  const [errorMsg, setErrorMsg] = useState('');
  const [notice, setNotice] = useState('');

  const query = useQuery({
    queryKey: ['admin-settings'],
    queryFn: ({ signal }) => adminService.listSettings(signal),
  });

  async function handleSaveKey(key: string, type: string) {
    setErrorMsg('');
    const raw = draft[key];
    if (raw === undefined) return;
    let parsed: unknown = raw;
    if (type === 'INTEGER') parsed = Number(raw);
    else if (type === 'BOOLEAN') parsed = raw === 'true';
    else if (type === 'STRING_LIST') parsed = raw.split(',').map((s) => s.trim()).filter(Boolean);
    try {
      await adminService.updateSettings({ [key]: parsed });
      setNotice(`Đã lưu cài đặt ${key}.`);
      await qc.invalidateQueries({ queryKey: ['admin-settings'] });
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Cài đặt không hợp lệ.');
    }
  }

  return (
    <main className="mx-auto grid max-w-4xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Cài đặt</h1>
      {errorMsg && <p role="alert" className="text-sm text-[var(--color-danger)]">{errorMsg}</p>}
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {query.isPending ? <Skeleton title="Đang tải cài đặt" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       <div className="grid gap-2">
         {query.data.map((s) => {
           const curVal = draft[s.key] ?? (Array.isArray(s.value) ? s.value.join(', ') : s.value === null ? '' : String(s.value));
           return (
             <Card key={s.key}>
               <div className="flex flex-wrap items-end justify-between gap-2 text-sm">
                 <div className="flex-1">
                   <Input
                     label={`${s.key} (${s.description})`}
                     value={curVal}
                     onChange={(e) => setDraft((prev) => ({ ...prev, [s.key]: e.target.value }))}
                   />
                 </div>
                 <Button size="sm" variant="primary" onClick={() => void handleSaveKey(s.key, s.type)}>Lưu</Button>
               </div>
             </Card>
           );
         })}
       </div>}
    </main>
  );
}
