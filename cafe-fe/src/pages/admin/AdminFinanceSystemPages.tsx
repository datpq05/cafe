import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useSearchParams } from 'react-router';
import { ConfirmDialog, EmptyState, ErrorState, Input, Modal, MoneyInput, Pagination, Skeleton, Switch, Toast } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import { posService } from '../../services/pos.service';
import { crmService } from '../../services/admin/crm.service';
import type { CashDirection, CashFund, SettingRow } from '../../types/admin';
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
  const [reviewPage, setReviewPage] = useState(0);
  const review = useQuery({
    queryKey: ['admin-payment-review', reviewPage],
    queryFn: ({ signal }) => crmService.paymentReview(reviewPage, signal),
  });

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
    <>
      <div className="head">
        <h1>Thu chi</h1>
        <button type="button" className="btn p" onClick={() => setCreateOpen(true)}>Lập phiếu thu chi</button>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      <section className="card col" aria-label="Thanh toán cần rà soát">
        <h2>Thanh toán cần rà soát</h2>
        {review.isPending ? <Skeleton title="Đang tải thanh toán cần rà soát" /> :
          review.isError ? <ErrorState description={review.error.message} onRetry={() => void review.refetch()} /> :
          !review.data.items.length ? <p>Không có thanh toán cần rà soát.</p> :
          <>
            <table className="grid-t">
              <thead><tr><th>Thời gian</th><th>Cổng thanh toán</th><th>Mã giao dịch</th><th>Mã phản hồi</th><th>Chữ ký hợp lệ</th></tr></thead>
              <tbody>{review.data.items.map((event) => <tr key={event.id}>
                <td>{formatDateTime(event.createdAt)}</td><td>{paymentProviderLabel(event.provider)}</td><td>{event.txnRef ?? '--'}</td>
                <td>{event.responseCode ?? '--'}</td><td>{event.signatureValid ? 'Có' : 'Không'}</td>
              </tr>)}</tbody>
            </table>
            <Pagination page={review.data.page} size={review.data.size} total={review.data.total} onPageChange={setReviewPage} />
          </>}
      </section>

      {fundsQuery.data && (
        <div className="kpis">
          {fundsQuery.data.map((f) => (
            <div className="kpi" key={f.fund}>
              <span className="mut">Quỹ {cashFundLabel(f.fund)}</span>
              <b>{formatVnd(f.balance)}</b>
            </div>
          ))}
        </div>
      )}

      {txQuery.isPending ? <Skeleton title="Đang tải sổ thu chi" /> :
       txQuery.isError ? <ErrorState description={txQuery.error.message} onRetry={() => void txQuery.refetch()} /> :
       !txQuery.data.items.length ? <EmptyState title="Chưa có phiếu thu chi" description="Lập phiếu mới để theo dõi dòng tiền." /> :
       <section className="card tw">
         <table className="grid-t">
           <thead>
             <tr>
               <th>Phiếu</th>
               <th>Thời gian</th>
               <th>Nội dung</th>
               <th>Nhóm</th>
               <th>Quỹ</th>
               <th className="r">Số tiền</th>
               <th><span className="sr-only">Thao tác</span></th>
             </tr>
           </thead>
           <tbody>
             {txQuery.data.items.map((t) => (
               <tr key={t.id}>
                 <td><b>{t.code}</b></td>
                 <td>{formatDateTime(t.createdAt)}</td>
                 <td>{t.note}</td>
                 <td>{t.categoryName}</td>
                 <td>{cashFundLabel(t.fund)} / {cashDirectionLabel(t.direction)}</td>
                 <td className={`r b7 ${t.direction === 'IN' ? 'ok' : ''}`}>{t.direction === 'IN' ? '+' : '-'}{formatVnd(t.amount)}</td>
                 <td>
                   <div className="row">
                     {t.reversesId && <span className="b y">Phiếu đảo</span>}
                     {t.reversed && <span className="b">Đã bị đảo</span>}
                     {!t.reversesId && !t.reversed && (
                       <button type="button" className="btn s" onClick={() => setReverseId(t.id)}>Đảo phiếu</button>
                     )}
                   </div>
                 </td>
               </tr>
             ))}
           </tbody>
         </table>
       </section>}

      {createOpen && (
        <Modal
          open
          title="Lập phiếu thu chi"
          onClose={() => setCreateOpen(false)}
          footer={<button type="button" className="btn p" disabled={!note.trim()} onClick={() => void handleCreate()}>Lưu phiếu</button>}
        >
          <div className="grid gap-3 text-sm">
            <select aria-label="Quỹ" className="in" value={fund} onChange={(e) => setFund(e.target.value as CashFund)}>
              <option value="BANK">BANK</option>
              <option value="CASH">CASH</option>
            </select>
            <select aria-label="Loại" className="in" value={direction} onChange={(e) => setDirection(e.target.value as CashDirection)}>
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
    </>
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
    <>
      <div className="head"><h1>Ca két</h1></div>
      {query.isPending ? <Skeleton title="Đang tải danh sách ca két" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có ca két" description="Chưa phát sinh ca két nào." /> :
       <section className="card tw">
         <table className="grid-t" style={{ minWidth: 800 }}>
           <thead>
             <tr>
               <th>Ca</th>
               <th>Thu ngân</th>
               <th className="r">Phải có</th>
               <th className="r">Đếm được</th>
               <th className="r">Lệch</th>
               <th>Duyệt</th>
             </tr>
           </thead>
           <tbody>
             {query.data.map((s) => (
               <tr key={s.id}>
                 <td><b>{s.register}</b></td>
                 <td>Mở bởi {s.openedByName}</td>
                 <td className="r">{formatVnd(s.expectedCash)}</td>
                 <td className="r">{s.countedCash !== null ? formatVnd(s.countedCash) : '--'}</td>
                 <td className={`r b7 ${s.difference ? 'bad' : ''}`}>{s.difference !== null ? formatVnd(s.difference) : '--'}</td>
                 <td>
                   <div className="row">
                     <span className={`b ${s.status === 'APPROVED' ? 'g' : 'y'}`}>{cashShiftStatusLabel(s.status)}</span>
                     {s.status === 'CLOSED' && (
                       <button type="button" className="btn s p" onClick={() => setApproveId(s.id)}>Duyệt ca</button>
                     )}
                   </div>
                 </td>
               </tr>
             ))}
           </tbody>
         </table>
       </section>}
      <ConfirmDialog
        open={approveId !== null}
        title="Duyệt chốt ca két?"
        description="Xác nhận số tiền bàn giao và đóng duyệt ca két."
        confirmLabel="Duyệt"
        cancelLabel="Hủy"
        onConfirm={() => approveId !== null && void handleApprove(approveId)}
        onCancel={() => setApproveId(null)}
      />
    </>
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
    <>
      <div className="head">
        <div className="row">
          <h1>Hóa đơn điện tử</h1>
          <span className="b y">Mô phỏng</span>
        </div>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {query.isPending ? <Skeleton title="Đang tải hóa đơn điện tử" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.items.length ? <EmptyState title="Chưa có hóa đơn điện tử" description="Yêu cầu xuất hóa đơn từ đơn đã thanh toán." /> :
       <section className="card tw">
         <table className="grid-t" style={{ minWidth: 800 }}>
           <thead>
             <tr>
               <th>Hóa đơn</th>
               <th>Đơn</th>
               <th>Người mua</th>
               <th className="r">Số tiền</th>
               <th>Trạng thái</th>
               <th><span className="sr-only">Thao tác</span></th>
             </tr>
           </thead>
           <tbody>
             {query.data.items.map((inv) => (
               <tr key={inv.id}>
                 <td>
                   <div className="col g4">
                     <b>{inv.invoiceNumber ?? `Yêu cầu #${inv.id}`}</b>
                     <span className="b y">{inv.label || 'Mô phỏng'}</span>
                   </div>
                 </td>
                 <td>#{inv.orderId}</td>
                 <td>
                   {inv.buyerName ?? '--'}
                   <div className="mut sm">MST: {inv.buyerTaxCode ?? '--'}</div>
                   {inv.errorMessage && <div className="bad sm">{inv.errorMessage}</div>}
                 </td>
                 <td className="r">{formatVnd(inv.amount)}</td>
                 <td><span className={`b ${inv.status === 'ISSUED' ? 'g' : inv.status === 'ERROR' ? 'r' : 'u'}`}>{einvoiceStatusLabel(inv.status)}</span></td>
                 <td>
                   <div className="row">
                     {inv.status === 'ERROR' && (
                       <button type="button" className="btn s p" onClick={() => { setRetryId(inv.id); setTaxCode(inv.buyerTaxCode ?? ''); }}>
                         Sửa MST &amp; Gửi lại
                       </button>
                     )}
                     {inv.status === 'ISSUED' && (
                       <button type="button" className="btn s" onClick={() => void adminService.adjustEInvoice(inv.id).then(() => { setNotice('Đã lập hóa đơn điều chỉnh (Mô phỏng).'); return qc.invalidateQueries({ queryKey: ['admin-einvoices'] }); })}>
                         Lập điều chỉnh
                       </button>
                     )}
                   </div>
                 </td>
               </tr>
             ))}
           </tbody>
         </table>
       </section>}

      {retryId !== null && (
        <Modal
          open
          title="Sửa mã số thuế và gửi lại (Mô phỏng)"
          onClose={() => setRetryId(null)}
          footer={<button type="button" className="btn p" onClick={() => void adminService.retryEInvoice(retryId, taxCode).then(() => { setRetryId(null); setNotice('Đã đưa về hàng chờ phát hành.'); return qc.invalidateQueries({ queryKey: ['admin-einvoices'] }); })}>Gửi lại</button>}
        >
          <Input label="Mã số thuế (10 hoặc 13 chữ số)" value={taxCode} onChange={(e) => setTaxCode(e.target.value)} />
        </Modal>
      )}
    </>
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
    <>
      <div className="head">
        <h1>Nhật ký</h1>
        <label className="f" style={{ minWidth: 260 }}>
          Lọc theo phân hệ (module)
          <input className="in" value={module} onChange={(e) => update('module', e.target.value)} placeholder="VD: settings, products, orders" />
        </label>
      </div>
      {query.isPending ? <Skeleton title="Đang tải nhật ký" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.items.length ? <EmptyState title="Không có bản ghi nhật ký" description="Thử xóa bộ lọc phân hệ." /> :
       <>
         <section className="card tw">
           <table className="grid-t" style={{ minWidth: 640 }}>
             <thead>
               <tr>
                 <th>Lúc</th>
                 <th>Người làm</th>
                 <th>Phân hệ</th>
                 <th>Thao tác</th>
               </tr>
             </thead>
             <tbody>
               {query.data.items.map((l) => (
                 <tr key={l.id}>
                   <td>{formatDateTime(l.createdAt)}</td>
                   <td><b>{l.employeeName ?? 'Hệ thống'}</b></td>
                   <td>{l.module} #{l.recordId ?? ''}</td>
                   <td>{l.action}</td>
                 </tr>
               ))}
             </tbody>
           </table>
         </section>
         <Pagination page={query.data.page} size={query.data.size} total={query.data.total} onPageChange={(p) => update('page', String(p))} />
       </>}
    </>
  );
}

const SETTING_GROUPS: { title: string; keys: Record<string, string> }[] = [
  {
    title: 'Cửa hàng',
    keys: {
      'store.name': 'Tên quán',
      'store.open_time': 'Giờ mở cửa',
      'store.close_time': 'Giờ đóng cửa',
    },
  },
  {
    title: 'Bán hàng',
    keys: {
      'order.allow_dine_in': 'Cho phép ăn tại chỗ',
      'order.allow_takeaway': 'Cho phép mang đi',
      'order.takeaway_prepaid': 'Đơn mang đi thu tiền trước',
      'order.prep_minutes': 'Thời gian pha chế dự kiến (phút)',
      'order.web_expire_minutes': 'Đơn web hết hạn sau (phút)',
    },
  },
  {
    title: 'Thanh toán',
    keys: {
      'payment.vnpay_expire_minutes': 'Link VNPAY hết hạn sau (phút)',
      'cash.reason_threshold': 'Ngưỡng chênh lệch két phải ghi lý do (đồng)',
      'tax.rate_percent': 'Thuế suất (%)',
    },
  },
  {
    title: 'Tích điểm',
    keys: {
      'loyalty.vnd_per_point': 'Số tiền để được 1 điểm (đồng)',
      'loyalty.vnd_per_point_redeemed': 'Giá trị quy đổi 1 điểm (đồng)',
    },
  },
  {
    title: 'Ca và lương',
    keys: {
      'attendance.grace_minutes': 'Cho phép đi trễ (phút)',
      'attendance.early_minutes': 'Cho phép chấm công sớm (phút)',
      'attendance.allowed_ips': 'Địa chỉ IP được chấm công',
      'payroll.overtime_percent': 'Hệ số tăng ca (%)',
      'payroll.insurance_employee_percent': 'Bảo hiểm người lao động (%)',
      'payroll.insurance_employer_percent': 'Bảo hiểm doanh nghiệp (%)',
      'payroll.advance_request_max_vnd': 'Giới hạn mỗi yêu cầu tạm ứng (đồng)',
    },
  },
  { title: 'Máy in và thiết bị', keys: {
    'printer.receipt_name': 'Máy in hóa đơn',
    'printer.paper_width_mm': 'Khổ giấy (mm)',
    'printer.auto_print_on_payment': 'Tự in khi thanh toán',
    'printer.kitchen_name': 'Máy in bếp',
  } },
  { title: 'Kho', keys: { 'inventory.stocktake_loss_limit_percent': 'Định mức hao hụt kiểm kho (%)' } },
];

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
    else if ((key === 'printer.receipt_name' || key === 'printer.kitchen_name') && !raw.trim()) parsed = null;
    try {
      await adminService.updateSettings({ [key]: parsed });
      setNotice(`Đã lưu cài đặt ${key}.`);
      await qc.invalidateQueries({ queryKey: ['admin-settings'] });
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Cài đặt không hợp lệ.');
    }
  }

  function renderRow(s: SettingRow, label: string) {
    const curVal = draft[s.key] ?? (Array.isArray(s.value) ? s.value.join(', ') : s.value === null ? '' : String(s.value));
    return (
      <div key={s.key} className="row" style={{ alignItems: 'flex-end' }}>
        <div className="grow">
          {s.type === 'BOOLEAN' ? (
            <div className="sb">
              <span className="f">{label}<span className="mut sm" style={{ fontWeight: 400 }}>{s.description}</span></span>
              <Switch
                label={label}
                checked={curVal === 'true'}
                onChange={(v) => setDraft((prev) => ({ ...prev, [s.key]: String(v) }))}
              />
            </div>
          ) : (
            <Input
              label={`${label} (${s.description})`}
              value={curVal}
              onChange={(e) => setDraft((prev) => ({ ...prev, [s.key]: e.target.value }))}
            />
          )}
        </div>
        <button type="button" className="btn s p" aria-label={`Lưu ${label}`} onClick={() => void handleSaveKey(s.key, s.type)}>Lưu</button>
      </div>
    );
  }

  const rows = query.data ?? [];
  const known = new Set(SETTING_GROUPS.flatMap((g) => Object.keys(g.keys)));
  const others = rows.filter((s) => !known.has(s.key));

  return (
    <>
      <div className="head"><h1>Cài đặt</h1></div>
      {errorMsg && <p role="alert" className="note y bad">{errorMsg}</p>}
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {query.isPending ? <Skeleton title="Đang tải cài đặt" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       <div className="two">
         {SETTING_GROUPS.map((g) => {
           const items = rows.filter((s) => s.key in g.keys);
           if (!items.length) return null;
           return (
             <section key={g.title} className="card col">
               <h2>{g.title}</h2>
               {items.map((s) => renderRow(s, g.keys[s.key]))}
             </section>
           );
         })}
         {others.length > 0 && (
           <section className="card col">
             <h2>Khác</h2>
             {others.map((s) => renderRow(s, s.key))}
           </section>
         )}
       </div>}
    </>
  );
}
import { cashDirectionLabel, cashFundLabel, cashShiftStatusLabel, einvoiceStatusLabel, paymentProviderLabel } from '../../utils/labels';
