import { useRef, useState } from 'react';
import { Link } from 'react-router';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ConfirmDialog, EmptyState, ErrorState, Input, Modal, MoneyInput, Skeleton, Toast } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import type { AdminStockDocumentRow, CashFund } from '../../types/admin';
import { formatDateTime } from '../../utils/datetime';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';

const DOC_STATUS: Record<AdminStockDocumentRow['status'], { label: string; cls: string }> = {
  DRAFT: { label: 'Nháp', cls: 'b y' },
  PENDING: { label: 'Chờ duyệt', cls: 'b y' },
  POSTED: { label: 'Đã ghi sổ', cls: 'b g' },
  CANCELLED: { label: 'Đã hủy', cls: 'b k' },
};

const STOCK_STATE = {
  OK: { label: 'Đủ', cls: 'b g' },
  LOW: { label: 'Cần nhập', cls: 'b r' },
  NEGATIVE: { label: 'Âm kho', cls: 'b r' },
  EXPIRING: { label: 'Gần hết hạn', cls: 'b y' },
} as const;

function DocStatus({ status }: { status: AdminStockDocumentRow['status'] }) {
  const s = DOC_STATUS[status];
  return <span className={s.cls}>{s.label}</span>;
}

export function AdminInventoryPage() {
  const [search, setSearch] = useState('');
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
                 <b>{ing.name} <span className="mut sm">({ing.code})</span></b>
                 <span className="r">{ing.onHand} {ing.unit}</span>
                 <span className="r">{ing.minStock} {ing.unit}</span>
                 <span className="r">{formatVnd(ing.stockValue)}</span>
                 <span className={STOCK_STATE[ing.stockState].cls}>{STOCK_STATE[ing.stockState].label}</span>
               </div>
             ))}
           </div>
         </section>
       </>}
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
               <b>{d.code}</b>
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
                {(ingredientsQuery.data ?? []).map((i) => <option key={i.id} value={i.id}>{i.name} ({i.unit})</option>)}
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
                  <option value={1}>Đơn vị kho ({selectedIng.unit})</option>
                  {selectedIng.purchaseUnits.map((u) => (
                    <option key={u.id} value={Number(u.factor)}>
                      {u.name} (1 = {u.factor} {selectedIng.unit})
                    </option>
                  ))}
                </select>
              </label>
            ) : null}
            <Input label="Số lượng đơn vị nhập" type="number" value={String(quantity)} onChange={(e) => setQuantity(Math.max(1, Number(e.target.value) || 1))} />
            <MoneyInput label="Đơn giá mỗi đơn vị nhập" value={unitPrice} onChange={setUnitPrice} />
            <p className="note">
              Quy đổi kho tạm tính: <strong>{convertedQty}</strong> {selectedIng?.unit ?? ''} · Thành tiền tạm tính: <strong>{formatVnd(estimatedAmount)}</strong> (chốt theo máy chủ khi lưu)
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
    await adminService.createStockDocument(
      {
        kind: 'COUNT',
        reason: reason.trim() || 'Kiểm kho định kỳ',
        lines: [{ ingredientId, quantity: Number(actualQty) }],
      },
      keyRef.current,
    );
    keyRef.current = createIdempotencyKey();
    setActualQty('');
    setReason('');
    setNotice('Đã ghi nhận phiếu kiểm kho mù.');
    await qc.invalidateQueries({ queryKey: ['admin-stock-docs', 'COUNT'] });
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
                <option key={i.id} value={i.id}>{i.name} ({i.unit})</option>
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
               <b>{d.code}</b>
               <span>{d.reason ?? ''}</span>
               <DocStatus status={d.status} />
             </div>
           ))}
         </div>
       </section>}
    </>
  );
}

const WASTE_COLS = { gridTemplateColumns: '120px 1.5fr 130px 130px' };

export function AdminWastePage() {
  const query = useQuery({
    queryKey: ['admin-stock-docs', 'WASTE'],
    queryFn: ({ signal }) => adminService.listStockDocuments('WASTE', signal),
  });
  return (
    <>
      <div className="head"><h1>Xuất hủy</h1></div>
      {query.isPending ? <Skeleton title="Đang tải phiếu hủy" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.items.length ? <EmptyState title="Chưa có phiếu xuất hủy" description="Không có hao hụt ghi nhận." /> :
       <section className="card tw">
         <div className="t">
           <div className="tr th" style={WASTE_COLS}><span>Phiếu</span><span>Lý do</span><span className="r">Giá trị</span><span>Tình trạng</span></div>
           {query.data.items.map((d) => (
             <div className="tr" style={WASTE_COLS} key={d.id}>
               <b>{d.code}</b>
               <span>{d.reason ?? 'Hủy hàng'}</span>
               <span className="r">{formatVnd(d.totalAmount)}</span>
               <DocStatus status={d.status} />
             </div>
           ))}
         </div>
       </section>}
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
               <span>{s.nextDue ? formatDateTime(s.nextDue) : 'Không có'}</span>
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
    </>
  );
}
