import { useRef, useState } from 'react';
import { Link } from 'react-router';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ConfirmDialog, EmptyState, ErrorState, Input, Modal, MoneyInput, Skeleton, Toast } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import { inventoryService } from '../../services/admin/inventory.service';
import type { Ingredient, PurchaseUnit, StockDocument, Supplier } from '../../types/admin-inventory';
import type { CashFund } from '../../types/admin';
import { formatDate, formatDateTime } from '../../utils/datetime';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';
import { ingredientUnitLabel, stockDocumentKindLabel, stockDocumentStatusLabel, stockStateLabel } from '../../utils/labels';

const DOC_STATUS: Record<string, { cls: string }> = {
  DRAFT: { cls: 'b y' },
  PENDING: { cls: 'b y' },
  SUBMITTED: { cls: 'b y' },
  POSTED: { cls: 'b g' },
  CANCELLED: { cls: 'b k' },
};

const STOCK_STATE = {
  OK: { cls: 'b g' },
  LOW: { cls: 'b r' },
  NEGATIVE: { cls: 'b r' },
  EXPIRING: { cls: 'b y' },
} as const;

function DocStatus({ status }: { status: string }) {
  const s = DOC_STATUS[status] ?? { cls: 'b' };
  return <span className={s.cls}>{stockDocumentStatusLabel(status)}</span>;
}

export function AdminInventoryPage() {
  const [search, setSearch] = useState('');
  const [selected, setSelected] = useState<number | null>(null);
  const suggestions = useQuery({ queryKey: ['inventory-suggestions'], queryFn: ({ signal }) => inventoryService.suggestions(signal) });
  const query = useQuery({
    queryKey: ['admin-ingredients'],
    queryFn: ({ signal }) => adminService.listIngredients(signal),
  });
  const all = query.data ?? [];
  const term = search.trim().toLowerCase();
  const rows = term ? all.filter((i) => i.name.toLowerCase().includes(term) || i.code.toLowerCase().includes(term)) : all;
  const lowCount = all.filter((i) => i.stockState === 'LOW' || i.stockState === 'NEGATIVE').length;
  const expiringCount = all.filter((i) => i.stockState === 'EXPIRING').length;
  const cols = { gridTemplateColumns: '1.5fr 110px 110px 140px 130px' };

  return (
    <>
      <div className="head">
        <h1>Tồn kho</h1>
        <div className="row">
          <Link className="btn" to="/admin/stocktakes">Kiểm kho</Link>
          <Link className="btn p" to="/admin/receipts">Nhập kho</Link>
        </div>
      </div>
      {suggestions.isPending ? <Skeleton title="Đang tải gợi ý nhập hàng" /> : suggestions.isError ? <ErrorState description={suggestions.error.message} onRetry={() => void suggestions.refetch()} /> : suggestions.data.length ? <div className="note">Gợi ý nhập hàng: {suggestions.data.map((s) => `${s.name}: ${s.suggestedPurchaseQty ?? s.neededBaseQty} ${s.purchaseUnitName ?? ingredientUnitLabel(s.unit)}`).join(' · ')}</div> : <p className="mut">Chưa có gợi ý nhập hàng.</p>}
      {query.isPending ? <Skeleton title="Đang tải tồn kho" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !all.length ? <EmptyState title="Chưa có nguyên liệu" description="Chưa khai báo nguyên liệu nào." /> :
       <>
         <div className="kpis">
           <div className="kpi"><span className="mut">Dưới mức tối thiểu</span><b className={lowCount ? 'bad' : ''}>{lowCount}</b></div>
           <div className="kpi"><span className="mut">Sắp hết hạn</span><b>{expiringCount}</b></div>
         </div>
         <div className="row">
           <input className="in grow" style={{ minWidth: 220 }} aria-label="Tìm nguyên liệu" placeholder="Tên nguyên liệu" value={search} onChange={(e) => setSearch(e.target.value)} />
         </div>
         <section className="card tw">
           <div className="t" style={{ minWidth: 760 }}>
             <div className="tr th" style={cols}>
               <span>Nguyên liệu</span><span className="r">Tồn</span><span className="r">Tối thiểu</span><span className="r">Giá trị tồn</span><span>Tình trạng</span>
             </div>
             {rows.map((ing) => (
               <div className="tr" style={cols} key={ing.id}>
                  <b><button type="button" className="btn" onClick={() => setSelected(ing.id)}>{ing.name}</button> <span className="mut sm">({ing.code})</span></b>
                  <span className="r">{ing.onHand} {ingredientUnitLabel(ing.unit)}</span>
                  <span className="r">{ing.minStock} {ingredientUnitLabel(ing.unit)}</span>
                 <span className="r">{formatVnd(ing.stockValue)}</span>
                  <span className={STOCK_STATE[ing.stockState].cls}>{stockStateLabel(ing.stockState)}</span>
               </div>
             ))}
           </div>
         </section>
       </>}
      {selected !== null && <IngredientDialog id={selected} onClose={() => setSelected(null)} />}
    </>
  );
}

const RECEIPT_COLS = { gridTemplateColumns: '110px 1.4fr 1.2fr 130px 120px 110px' };

export function AdminReceiptsPage() {
  const qc = useQueryClient();
  const [createOpen, setCreateOpen] = useState(false);
  const [ingredientId, setIngredientId] = useState(0);
  const [unitFactor, setUnitFactor] = useState(1);
  const [quantity, setQuantity] = useState(1);
  const [unitPrice, setUnitPrice] = useState(100_000);
  const [confirmPostId, setConfirmPostId] = useState<number | null>(null);
  const [notice, setNotice] = useState('');
  const [detailId, setDetailId] = useState<number | null>(null);
  const keyRef = useRef(createIdempotencyKey());

  const docsQuery = useQuery({
    queryKey: ['admin-stock-docs', 'RECEIPT'],
    queryFn: ({ signal }) => adminService.listStockDocuments('RECEIPT', signal),
  });
  const ingredientsQuery = useQuery({
    queryKey: ['admin-ingredients'],
    queryFn: ({ signal }) => adminService.listIngredients(signal),
  });

  const selectedIng = (ingredientsQuery.data ?? []).find((i) => i.id === ingredientId);
  const convertedQty = quantity * unitFactor;
  const estimatedAmount = quantity * unitPrice;

  async function handleCreate() {
    if (!ingredientId) return;
    await adminService.createStockDocument(
      {
        kind: 'RECEIPT',
        lines: [{ ingredientId, quantity: convertedQty, unitCost: unitFactor > 0 ? Math.round(unitPrice / unitFactor) : unitPrice }],
      },
      keyRef.current,
    );
    keyRef.current = createIdempotencyKey();
    setCreateOpen(false);
    setNotice('Đã tạo phiếu nhập nháp.');
    await qc.invalidateQueries({ queryKey: ['admin-stock-docs', 'RECEIPT'] });
  }

  async function handlePost(id: number) {
    await adminService.postStockDocument(id);
    setConfirmPostId(null);
    setNotice('Đã ghi sổ phiếu nhập kho.');
    await qc.invalidateQueries({ queryKey: ['admin-stock-docs', 'RECEIPT'] });
  }

  return (
    <>
      <div className="head">
        <h1>Nhập kho</h1>
        <button type="button" className="btn p" onClick={() => setCreateOpen(true)}>Tạo phiếu nhập</button>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}

      {docsQuery.isPending ? <Skeleton title="Đang tải phiếu nhập" /> :
       docsQuery.isError ? <ErrorState description={docsQuery.error.message} onRetry={() => void docsQuery.refetch()} /> :
       !docsQuery.data.items.length ? <EmptyState title="Chưa có phiếu nhập kho" description="Tạo phiếu nhập mới khi hàng về." /> :
       <section className="card tw">
         <div className="t" style={{ minWidth: 640 }}>
           <div className="tr th" style={RECEIPT_COLS}>
             <span>Phiếu</span><span>Nhà cung cấp</span><span>Ngày tạo</span><span className="r">Thành tiền</span><span>Tình trạng</span><span />
           </div>
           {docsQuery.data.items.map((d) => (
             <div className="tr" style={RECEIPT_COLS} key={d.id}>
                <b><button type="button" className="btn" onClick={() => setDetailId(d.id)}>{d.code}</button></b>
               <span>{d.supplierName ?? 'NCC lẻ'}</span>
               <span>{formatDateTime(d.createdAt)}</span>
               <span className="r">{formatVnd(d.totalAmount)}</span>
               <DocStatus status={d.status} />
               <span className="r">
                 {d.status !== 'POSTED' && d.status !== 'CANCELLED' && (
                   <button type="button" className="btn p" onClick={() => setConfirmPostId(d.id)}>Ghi sổ</button>
                 )}
               </span>
             </div>
           ))}
         </div>
       </section>}

      {createOpen && (
        <Modal
          open
          title="Tạo phiếu nhập kho"
          onClose={() => setCreateOpen(false)}
          footer={<button type="button" className="btn p" disabled={!ingredientId} onClick={() => void handleCreate()}>Lưu phiếu nhập</button>}
        >
          <div className="col">
            <label className="f">
              Nguyên liệu
              <select
                className="in"
                value={ingredientId}
                onChange={(e) => {
                  const id = Number(e.target.value);
                  setIngredientId(id);
                  setUnitFactor(1);
                }}
              >
                <option value={0}>-- Chọn nguyên liệu --</option>
                {(ingredientsQuery.data ?? []).map((i) => <option key={i.id} value={i.id}>{i.name} ({ingredientUnitLabel(i.unit)})</option>)}
              </select>
            </label>
            {selectedIng?.purchaseUnits?.length ? (
              <label className="f">
                Đơn vị nhập
                <select
                  className="in"
                  value={unitFactor}
                  onChange={(e) => setUnitFactor(Number(e.target.value) || 1)}
                >
                  <option value={1}>Đơn vị kho ({ingredientUnitLabel(selectedIng.unit)})</option>
                  {selectedIng.purchaseUnits.map((u) => (
                    <option key={u.id} value={Number(u.factor)}>
                      {u.name} (1 = {u.factor} {ingredientUnitLabel(selectedIng.unit)})
                    </option>
                  ))}
                </select>
              </label>
            ) : null}
            <Input label="Số lượng đơn vị nhập" type="number" value={String(quantity)} onChange={(e) => setQuantity(Math.max(1, Number(e.target.value) || 1))} />
            <MoneyInput label="Đơn giá mỗi đơn vị nhập" value={unitPrice} onChange={setUnitPrice} />
            <p className="note">
              Quy đổi kho tạm tính: <strong>{convertedQty}</strong> {ingredientUnitLabel(selectedIng?.unit)} · Thành tiền tạm tính: <strong>{formatVnd(estimatedAmount)}</strong> (chốt theo máy chủ khi lưu)
            </p>
          </div>
        </Modal>
      )}

      <ConfirmDialog
        open={confirmPostId !== null}
        title="Ghi sổ phiếu nhập kho?"
        description="Sau khi ghi sổ, phiếu không thể sửa hoặc xóa và sẽ cập nhật tồn kho cùng giá vốn."
        confirmLabel="Xác nhận ghi sổ"
        cancelLabel="Hủy"
        onConfirm={() => confirmPostId !== null && void handlePost(confirmPostId)}
        onCancel={() => setConfirmPostId(null)}
      />
      {detailId !== null && <StockDialog id={detailId} onClose={() => setDetailId(null)} />}
    </>
  );
}

const COUNT_COLS = { gridTemplateColumns: '120px 1fr 130px' };

export function AdminStocktakesPage() {
  const qc = useQueryClient();
  const [ingredientId, setIngredientId] = useState(0);
  const [actualQty, setActualQty] = useState('');
  const [reason, setReason] = useState('');
  const [notice, setNotice] = useState('');
  const [countError, setCountError] = useState('');
  const [detailId, setDetailId] = useState<number | null>(null);
  const keyRef = useRef(createIdempotencyKey());

  const ingredientsQuery = useQuery({
    queryKey: ['admin-ingredients'],
    queryFn: ({ signal }) => adminService.listIngredients(signal),
  });
  const docsQuery = useQuery({
    queryKey: ['admin-stock-docs', 'COUNT'],
    queryFn: ({ signal }) => adminService.listStockDocuments('COUNT', signal),
  });

  async function handleSubmitCount() {
    if (!ingredientId || actualQty === '') return;
    setCountError('');
    try {
    await adminService.createStockDocument(
      {
        kind: 'COUNT',
        reason: reason.trim() || 'Kiểm kho định kỳ',
        lines: [{ ingredientId, actualQuantity: Number(actualQty) }],
      },
      keyRef.current,
    );
    keyRef.current = createIdempotencyKey();
    setActualQty('');
    setReason('');
    setNotice('Đã ghi nhận phiếu kiểm kho mù.');
    await qc.invalidateQueries({ queryKey: ['admin-stock-docs', 'COUNT'] });
    } catch (error) {
      setCountError(error instanceof Error ? error.message : 'Không thể lập phiếu kiểm kho.');
    }
  }

  return (
    <>
      <div className="head">
        <div>
          <h1>Kiểm kho (kiểm mù)</h1>
          <p className="mut">Số tồn hệ thống được ẩn trong lúc đếm để đảm bảo kiểm kê khách quan.</p>
        </div>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {countError && <p role="alert">{countError}</p>}

      <section className="card col">
        <div className="col">
          <label className="f">
            Chọn nguyên liệu kiểm kê
            <select
              aria-label="Chọn nguyên liệu kiểm kê"
              className="in"
              value={ingredientId}
              onChange={(e) => setIngredientId(Number(e.target.value))}
            >
              <option value={0}>-- Chọn nguyên liệu --</option>
              {(ingredientsQuery.data ?? []).map((i) => (
                <option key={i.id} value={i.id}>{i.name} ({ingredientUnitLabel(i.unit)})</option>
              ))}
            </select>
          </label>
          <Input label="Số lượng thực tế đếm được" type="number" value={actualQty} onChange={(e) => setActualQty(e.target.value)} />
          <Input label="Ghi chú kiểm kho" value={reason} onChange={(e) => setReason(e.target.value)} />
          <button type="button" className="btn p" style={{ alignSelf: 'flex-start' }} disabled={!ingredientId || actualQty === ''} onClick={() => void handleSubmitCount()}>
            Lưu phiếu kiểm kho
          </button>
        </div>
      </section>

      {docsQuery.isPending ? <Skeleton title="Đang tải phiếu kiểm" /> :
       docsQuery.isError ? <ErrorState description={docsQuery.error.message} onRetry={() => void docsQuery.refetch()} /> :
       !docsQuery.data.items.length ? <EmptyState title="Chưa có phiếu kiểm" description="Tạo phiếu kiểm ở trên." /> :
       <section className="card tw">
         <div className="t">
           <div className="tr th" style={COUNT_COLS}><span>Phiếu</span><span>Ghi chú</span><span>Tình trạng</span></div>
           {docsQuery.data.items.map((d) => (
             <div className="tr" style={COUNT_COLS} key={d.id}>
                <b><button type="button" className="btn" onClick={() => setDetailId(d.id)}>{d.code}</button></b>
               <span>{d.reason ?? ''}</span>
               <DocStatus status={d.status} />
             </div>
           ))}
         </div>
        </section>}
      {detailId !== null && <StockDialog id={detailId} onClose={() => setDetailId(null)} />}
    </>
  );
}

const WASTE_COLS = { gridTemplateColumns: '120px 1.5fr 130px 130px' };

export function AdminWastePage() {
  const [month, setMonth] = useState('');
  const [detailId, setDetailId] = useState<number | null>(null);
  const report = useQuery({ queryKey: ['inventory-waste-report', month], queryFn: ({ signal }) => inventoryService.wasteReport(month, signal) });
  const query = useQuery({
    queryKey: ['admin-stock-docs', 'WASTE'],
    queryFn: ({ signal }) => adminService.listStockDocuments('WASTE', signal),
  });
  return (
    <>
      <div className="head"><h1>Xuất hủy</h1></div>
      <label className="f">Tháng báo cáo<input className="in" type="month" value={month} onChange={(e) => setMonth(e.target.value)} /></label>
      {report.isPending ? <Skeleton title="Đang tải báo cáo hao hụt" /> : report.isError ? <ErrorState description={report.error.message} onRetry={() => void report.refetch()} /> : !report.data.length ? <EmptyState title="Chưa có báo cáo hao hụt" description="Không có dữ liệu trong kỳ." /> : <section className="card"><h2>Báo cáo hao hụt</h2>{report.data.map((r) => <p key={r.ingredientId}>{r.name}: xuất hủy {r.wasteQty} {ingredientUnitLabel(r.unit)}, thiếu kiểm kho {r.countShortageQty} {ingredientUnitLabel(r.unit)}, tỷ lệ {r.lossPercent}% {r.overLimit ? '(Vượt định mức)' : ''}</p>)}</section>}
      {query.isPending ? <Skeleton title="Đang tải phiếu hủy" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.items.length ? <EmptyState title="Chưa có phiếu xuất hủy" description="Không có hao hụt ghi nhận." /> :
       <section className="card tw">
         <div className="t">
           <div className="tr th" style={WASTE_COLS}><span>Phiếu</span><span>Lý do</span><span className="r">Giá trị</span><span>Tình trạng</span></div>
           {query.data.items.map((d) => (
             <div className="tr" style={WASTE_COLS} key={d.id}>
                <b><button type="button" className="btn" onClick={() => setDetailId(d.id)}>{d.code}</button></b>
               <span>{d.reason ?? 'Hủy hàng'}</span>
               <span className="r">{formatVnd(d.totalAmount)}</span>
               <DocStatus status={d.status} />
             </div>
           ))}
         </div>
        </section>}
      {detailId !== null && <StockDialog id={detailId} onClose={() => setDetailId(null)} />}
    </>
  );
}

const SUPPLIER_COLS = { gridTemplateColumns: '1.5fr 1fr 130px 130px 110px' };

export function AdminSuppliersPage() {
  const qc = useQueryClient();
  const [paySupId, setPaySupId] = useState<number | null>(null);
  const [amount, setAmount] = useState(100_000);
  const [fund, setFund] = useState<CashFund>('BANK');
  const [note, setNote] = useState('Trả công nợ NCC');
  const [editId, setEditId] = useState<number | null>(null);
  const suppliers = useQuery({ queryKey: ['inventory-suppliers'], queryFn: ({ signal }) => inventoryService.suppliers(signal) });
  const keyRef = useRef(createIdempotencyKey());

  const query = useQuery({
    queryKey: ['admin-supplier-debts'],
    queryFn: ({ signal }) => adminService.listSupplierDebts(signal),
  });

  async function handlePay() {
    if (!paySupId) return;
    await adminService.paySupplierDebt(paySupId, { amount, fund, note }, keyRef.current);
    keyRef.current = createIdempotencyKey();
    setPaySupId(null);
    await qc.invalidateQueries({ queryKey: ['admin-supplier-debts'] });
  }

  return (
    <>
      <div className="head">
        <div>
          <h1>Nhà cung cấp</h1>
        </div>
      </div>
      {suppliers.isPending ? <Skeleton title="Đang tải thông tin nhà cung cấp" /> : suppliers.isError ? <ErrorState description={suppliers.error.message} onRetry={() => void suppliers.refetch()} /> : suppliers.data.length === 0 ? <p>Chưa có nhà cung cấp.</p> : <section className="card"><h2>Thông tin nhà cung cấp</h2>{suppliers.data.map((s) => <p key={s.id}>{s.name} <button type="button" className="btn" onClick={() => setEditId(s.id)}>Sửa {s.name}</button></p>)}</section>}
      {query.isPending ? <Skeleton title="Đang tải nhà cung cấp" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có nhà cung cấp" description="Thêm nhà cung cấp để theo dõi công nợ." /> :
       <section className="card tw">
         <div className="t" style={{ minWidth: 640 }}>
           <div className="tr th" style={SUPPLIER_COLS}><span>Nhà cung cấp</span><span>Cung cấp</span><span className="r">Đang nợ</span><span>Hạn trả</span><span /></div>
           {query.data.map((s) => (
             <div className="tr" style={SUPPLIER_COLS} key={s.id}>
               <b>{s.name}</b>
               <span>{s.supplies ?? ''}</span>
               <span className={`r ${(s.debt ?? 0) > 0 ? 'bad' : ''}`}>{formatVnd(s.debt ?? 0)}</span>
               <span>{s.nextDue ? formatDate(s.nextDue) : 'Không có'}</span>
               <span className="r">
                 {(s.debt ?? 0) > 0 && (
                   <button type="button" className="btn p" onClick={() => { setPaySupId(s.id); setAmount(s.debt ?? 0); }}>
                     Trả nợ
                   </button>
                 )}
               </span>
             </div>
           ))}
         </div>
       </section>}

      {paySupId !== null && (
        <Modal
          open
          title="Thanh toán công nợ NCC"
          onClose={() => setPaySupId(null)}
          footer={<button type="button" className="btn p" onClick={() => void handlePay()}>Xác nhận chi trả</button>}
        >
          <div className="col">
            <MoneyInput label="Số tiền trả" value={amount} onChange={setAmount} />
            <label className="f">
              Nguồn tiền
              <select
                className="in"
                value={fund}
                onChange={(e) => setFund(e.target.value as CashFund)}
              >
                <option value="BANK">Ngân hàng</option>
                <option value="CASH">Tiền mặt</option>
              </select>
            </label>
            <Input label="Diễn giải" value={note} onChange={(e) => setNote(e.target.value)} />
          </div>
        </Modal>
      )}
      {editId !== null && suppliers.data?.find((s) => s.id === editId) && <SupplierEditor supplier={suppliers.data.find((s) => s.id === editId)!} onClose={() => setEditId(null)} />}
    </>
  );
}

function IngredientDialog({ id, onClose }: { id: number; onClose: () => void }) {
  const detail = useQuery({ queryKey: ['inventory-ingredient', id], queryFn: ({ signal }) => inventoryService.ingredient(id, signal) });
  const [page, setPage] = useState(0);
  const history = useQuery({ queryKey: ['inventory-movements', id, page], queryFn: ({ signal }) => inventoryService.movements(id, page, signal) });
  return <Modal open title="Chi tiết nguyên liệu" onClose={onClose}>
    {detail.isPending ? <Skeleton title="Đang tải nguyên liệu" /> : detail.isError ? <ErrorState description={detail.error.message} onRetry={() => void detail.refetch()} /> : <IngredientEditor key={detail.data.id} ingredient={detail.data} />}
    <h3>Lịch sử nhập xuất</h3>
    {history.isPending ? <Skeleton title="Đang tải lịch sử" /> : history.isError ? <ErrorState description={history.error.message} onRetry={() => void history.refetch()} /> : !history.data.items.items.length ? <p>Chưa có phát sinh.</p> : <>{history.data.items.items.map((m) => <p key={m.id}>{formatDateTime(m.createdAt)} · {stockDocumentKindLabel(m.kind)} · {m.quantity} · {formatVnd(m.value)}</p>)}<button type="button" className="btn" disabled={page === 0} onClick={() => setPage(page - 1)}>Trang trước</button><button type="button" className="btn" disabled={(page + 1) * history.data.items.size >= history.data.items.total} onClick={() => setPage(page + 1)}>Trang sau</button></>}
  </Modal>;
}

function IngredientEditor({ ingredient }: { ingredient: Ingredient }) {
  const qc = useQueryClient();
  const [form, setForm] = useState(ingredient);
  const [units, setUnits] = useState<PurchaseUnit[]>(ingredient.purchaseUnits ?? []);
  const refresh = async () => { await Promise.all([qc.invalidateQueries({ queryKey: ['admin-ingredients'] }), qc.invalidateQueries({ queryKey: ['inventory-ingredient', ingredient.id] }), qc.invalidateQueries({ queryKey: ['inventory-suggestions'] })]); };
  const save = useMutation({ mutationFn: () => inventoryService.updateIngredient(ingredient.id, { code: form.code, name: form.name, kind: form.kind, unit: form.unit, minStock: form.minStock, wasteLimitPercent: form.wasteLimitPercent, active: form.active }), onSuccess: refresh });
  const saveUnits = useMutation({ mutationFn: () => inventoryService.purchaseUnits(ingredient.id, units), onSuccess: refresh });
  return <div className="col">
    <label className="f">Mã nguyên liệu<input className="in" value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} /></label>
    <label className="f">Tên nguyên liệu<input className="in" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></label>
    <label className="f">Loại nguyên liệu<select className="in" value={form.kind} onChange={(e) => setForm({ ...form, kind: e.target.value as Ingredient['kind'] })}><option value="RAW">Nguyên liệu</option><option value="PACKAGING">Bao bì</option><option value="SEMI_FINISHED">Bán thành phẩm</option><option value="RESALE">Hàng bán lại</option></select></label>
    <label className="f">Đơn vị kho<select className="in" value={form.unit} onChange={(e) => setForm({ ...form, unit: e.target.value as Ingredient['unit'] })}><option value="g">g</option><option value="ml">ml</option><option value="pcs">cái</option></select></label>
    <label className="f">Mức tối thiểu<input className="in" type="number" min="0" step="any" value={form.minStock} onChange={(e) => setForm({ ...form, minStock: Number(e.target.value) })} /></label>
    <label className="f">Định mức hao hụt (%)<input className="in" type="number" min="0" step="any" value={form.wasteLimitPercent} onChange={(e) => setForm({ ...form, wasteLimitPercent: Number(e.target.value) })} /></label>
    <label className="f"><input type="checkbox" checked={form.active} onChange={(e) => setForm({ ...form, active: e.target.checked })} /> Đang hoạt động</label>
    <p>Giá vốn: {ingredient.unitCost ?? 'Chưa có'}</p>
    <button type="button" className="btn p" disabled={save.isPending} onClick={() => save.mutate()}>Lưu nguyên liệu</button>{save.isError && <p role="alert">{save.error.message}</p>}{save.isSuccess && <p>Đã lưu nguyên liệu.</p>}
    <h3>Đơn vị nhập</h3>{units.map((u, index) => <div key={u.id ?? `new-${index}`} className="row"><label className="f">Tên đơn vị {index + 1}<input className="in" value={u.name} onChange={(e) => setUnits(units.map((v, i) => i === index ? { ...v, name: e.target.value } : v))} /></label><label className="f">Hệ số {index + 1}<input className="in" type="number" min="0.001" step="any" value={u.factor} onChange={(e) => setUnits(units.map((v, i) => i === index ? { ...v, factor: Number(e.target.value) } : v))} /></label><button type="button" className="btn" onClick={() => setUnits(units.filter((_, i) => i !== index))}>Xóa đơn vị {index + 1}</button></div>)}
    <button type="button" className="btn" onClick={() => setUnits([...units, { name: '', factor: 1 }])}>Thêm đơn vị nhập</button><button type="button" className="btn p" disabled={saveUnits.isPending} onClick={() => saveUnits.mutate()}>Lưu đơn vị nhập</button>{saveUnits.isError && <p role="alert">{saveUnits.error.message}</p>}{saveUnits.isSuccess && <p>Đã lưu đơn vị nhập.</p>}
  </div>;
}

function StockDialog({ id, onClose }: { id: number; onClose: () => void }) {
  const query = useQuery({ queryKey: ['inventory-document', id], queryFn: ({ signal }) => inventoryService.document(id, signal) });
  return <Modal open title="Chi tiết phiếu kho" onClose={onClose}>{query.isPending ? <Skeleton title="Đang tải phiếu" /> : query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> : <StockEditor key={query.data.id} document={query.data} onClose={onClose} />}</Modal>;
}

function StockEditor({ document, onClose }: { document: StockDocument; onClose: () => void }) {
  const qc = useQueryClient();
  const [form, setForm] = useState(document);
  const [saved, setSaved] = useState(document);
  const [confirm, setConfirm] = useState(false);
  const refresh = async () => { await Promise.all([qc.invalidateQueries({ queryKey: ['admin-stock-docs'] }), qc.invalidateQueries({ queryKey: ['inventory-document', document.id] }), qc.invalidateQueries({ queryKey: ['admin-ingredients'] }), qc.invalidateQueries({ queryKey: ['inventory-suggestions'] }), qc.invalidateQueries({ queryKey: ['inventory-waste-report'] })]); };
  const action = useMutation({ mutationFn: async (type: 'save' | 'submit' | 'cancel') => {
    if (type === 'submit') return inventoryService.submitDocument(document.id);
    if (type === 'cancel') return inventoryService.cancelDocument(document.id);
    return inventoryService.updateDocument(document.id, { kind: form.kind, supplierId: form.supplierId, invoiceNo: form.invoiceNo, reason: form.reason, attachmentUrl: form.attachmentUrl, dueOn: form.dueOn, lines: form.lines.map(({ id, ingredientId, purchaseUnitId, quantity, unitPrice, lotCode, expiresOn, actualQuantity, reason }) => ({ id, ingredientId, purchaseUnitId, quantity, unitPrice, lotCode, expiresOn, actualQuantity, reason })) });
  }, onSuccess: async (data) => { setForm(data); setSaved(data); setConfirm(false); await refresh(); } });
  const draft = form.status === 'DRAFT';
  const editable = draft || (form.status === 'SUBMITTED' && form.kind !== 'COUNT');
  const dirty = JSON.stringify(form) !== JSON.stringify(saved);
  return <div className="col"><p>{form.code} · <DocStatus status={form.status} /></p><label className="f">Ghi chú phiếu<input className="in" disabled={!editable} value={form.reason ?? ''} onChange={(e) => setForm({ ...form, reason: e.target.value })} /></label>
    {form.kind === 'COUNT' && <div><p>Định mức hao hụt: {form.lossLimitPercent == null ? '—' : `${form.lossLimitPercent}%`}</p>{(form.status === 'SUBMITTED' || form.status === 'POSTED') && <><p>Hao hụt thực tế: {form.actualLossPercent == null ? '—' : `${form.actualLossPercent.toFixed(2)}%`}</p>{form.overLossLimit && <p className="note y">Vượt định mức</p>}</>}</div>}
    {form.kind === 'COUNT' && !draft && <p className="note">Số đếm đã gửi không thể sửa. Nếu cần sửa sai, hãy dùng phiếu điều chỉnh có lý do.</p>}
    {form.lines.map((line, index) => <div key={line.id} className="card"><b>{line.ingredientName}</b>{form.kind !== 'COUNT' && <label className="f">Số lượng<input className="in" type="number" step="any" disabled={!editable} value={line.quantity ?? ''} onChange={(e) => setForm({ ...form, lines: form.lines.map((l, i) => i === index ? { ...l, quantity: e.target.value === '' ? null : Number(e.target.value) } : l) })} /></label>}{form.kind === 'COUNT' && (draft ? <label className="f">Số lượng thực tế<input className="in" type="number" step="any" value={line.actualQuantity ?? ''} onChange={(e) => setForm({ ...form, lines: form.lines.map((l, i) => i === index ? { ...l, actualQuantity: e.target.value === '' ? null : Number(e.target.value) } : l) })} /></label> : <p>Số lượng thực tế: {line.actualQuantity ?? '—'}</p>)}<p>Đơn giá: {line.unitPrice ?? '—'}</p></div>)}
    {action.isError && <p role="alert">{action.error.message}</p>}{action.isSuccess && <p>Đã cập nhật phiếu.</p>}
    {editable && <button type="button" className="btn p" disabled={action.isPending} onClick={() => action.mutate('save')}>Lưu phiếu</button>}
    {draft && dirty && <p className="note">Hãy lưu các thay đổi trước khi gửi duyệt.</p>}
    {draft && <button type="button" className="btn" disabled={action.isPending || dirty} onClick={() => action.mutate('submit')}>Gửi duyệt</button>}
    {editable && <button type="button" className="btn d" disabled={action.isPending} onClick={() => setConfirm(true)}>Hủy phiếu</button>}
    <ConfirmDialog open={confirm} title="Hủy phiếu kho?" description="Phiếu đã hủy không thể tiếp tục xử lý." confirmLabel="Xác nhận hủy phiếu" cancelLabel="Quay lại" onConfirm={() => action.mutate('cancel')} onCancel={() => setConfirm(false)} />
    <button type="button" className="btn" onClick={onClose}>Đóng</button></div>;
}

function SupplierEditor({ supplier, onClose }: { supplier: Supplier; onClose: () => void }) {
  const qc = useQueryClient();
  const [form, setForm] = useState(supplier);
  const save = useMutation({ mutationFn: () => inventoryService.updateSupplier(supplier.id, { name: form.name, phone: form.phone, taxCode: form.taxCode, supplies: form.supplies, paymentTermDays: form.paymentTermDays, active: form.active }), onSuccess: async () => { await Promise.all([qc.invalidateQueries({ queryKey: ['inventory-suppliers'] }), qc.invalidateQueries({ queryKey: ['admin-supplier-debts'] })]); onClose(); } });
  return <Modal open title="Sửa nhà cung cấp" onClose={onClose}><div className="col"><label className="f">Tên nhà cung cấp<input className="in" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></label><label className="f">Số điện thoại<input className="in" value={form.phone ?? ''} onChange={(e) => setForm({ ...form, phone: e.target.value })} /></label><label className="f">Mã số thuế<input className="in" value={form.taxCode ?? ''} onChange={(e) => setForm({ ...form, taxCode: e.target.value })} /></label><label className="f">Cung cấp<input className="in" value={form.supplies ?? ''} onChange={(e) => setForm({ ...form, supplies: e.target.value })} /></label><label className="f">Số ngày công nợ<input className="in" type="number" min="0" value={form.paymentTermDays} onChange={(e) => setForm({ ...form, paymentTermDays: Number(e.target.value) })} /></label><label className="f"><input type="checkbox" checked={form.active} onChange={(e) => setForm({ ...form, active: e.target.checked })} /> Đang hoạt động</label>{save.isError && <p role="alert">{save.error.message}</p>}<button type="button" className="btn p" disabled={save.isPending} onClick={() => save.mutate()}>Lưu nhà cung cấp</button></div></Modal>;
}
