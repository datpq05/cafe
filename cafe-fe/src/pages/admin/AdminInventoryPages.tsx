import { useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Badge, Button, Card, ConfirmDialog, EmptyState, ErrorState, Input, Modal, MoneyInput, Skeleton, Toast } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import type { CashFund } from '../../types/admin';
import { formatDateTime } from '../../utils/datetime';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';

export function AdminInventoryPage() {
  const query = useQuery({
    queryKey: ['admin-ingredients'],
    queryFn: ({ signal }) => adminService.listIngredients(signal),
  });

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Tồn kho</h1>
      {query.isPending ? <Skeleton title="Đang tải tồn kho" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có nguyên liệu" description="Chưa khai báo nguyên liệu nào." /> :
       <div className="grid gap-2">
         {query.data.map((ing) => (
           <Card key={ing.id}>
             <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
               <div>
                 <p className="font-bold">{ing.name} ({ing.code})</p>
                 <p className="text-xs text-[var(--color-muted)]">
                   Tồn: {ing.onHand} {ing.unit} · Tối thiểu: {ing.minStock} {ing.unit} · Giá trị: {formatVnd(ing.stockValue)}
                 </p>
               </div>
               <Badge variant={ing.stockState === 'OK' ? 'success' : ing.stockState === 'NEGATIVE' ? 'danger' : 'warning'}>
                 {ing.stockState}
               </Badge>
             </div>
           </Card>
         ))}
       </div>}
    </main>
  );
}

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
    <main className="mx-auto grid max-w-5xl gap-4 p-4">
      <div className="flex items-center justify-between">
        <h1 className="font-serif text-2xl font-bold">Nhập kho</h1>
        <Button variant="primary" onClick={() => setCreateOpen(true)}>Tạo phiếu nhập</Button>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}

      {docsQuery.isPending ? <Skeleton title="Đang tải phiếu nhập" /> :
       docsQuery.isError ? <ErrorState description={docsQuery.error.message} onRetry={() => void docsQuery.refetch()} /> :
       !docsQuery.data.items.length ? <EmptyState title="Chưa có phiếu nhập kho" description="Tạo phiếu nhập mới khi hàng về." /> :
       <div className="grid gap-2">
         {docsQuery.data.items.map((d) => (
           <Card key={d.id}>
             <div className="flex items-center justify-between text-sm">
               <div>
                 <p className="font-bold">{d.code} · {d.supplierName ?? 'NCC lẻ'}</p>
                 <p className="text-xs text-[var(--color-muted)]">{formatDateTime(d.createdAt)} · {formatVnd(d.totalAmount)}</p>
               </div>
               <div className="flex items-center gap-2">
                 <Badge variant={d.status === 'POSTED' ? 'success' : 'warning'}>{d.status}</Badge>
                 {d.status !== 'POSTED' && d.status !== 'CANCELLED' && (
                   <Button size="sm" variant="primary" onClick={() => setConfirmPostId(d.id)}>Ghi sổ</Button>
                 )}
               </div>
             </div>
           </Card>
         ))}
       </div>}

      {createOpen && (
        <Modal
          open
          title="Tạo phiếu nhập kho"
          onClose={() => setCreateOpen(false)}
          footer={<Button variant="primary" disabled={!ingredientId} onClick={() => void handleCreate()}>Lưu phiếu nhập</Button>}
        >
          <div className="grid gap-3 text-sm">
            <label className="grid gap-1 font-medium">
              Nguyên liệu
              <select
                className="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-2"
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
              <label className="grid gap-1 font-medium">
                Đơn vị nhập
                <select
                  className="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-2"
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
            <p className="text-xs text-[var(--color-muted)]">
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
    </main>
  );
}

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
    <main className="mx-auto grid max-w-5xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Kiểm kho (kiểm mù)</h1>
      <p className="text-sm text-[var(--color-muted)]">
        Số tồn hệ thống được ẩn trong lúc đếm để đảm bảo kiểm kê khách quan.
      </p>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}

      <Card>
        <div className="grid gap-3">
          <label className="grid gap-1 text-sm font-medium">
            Chọn nguyên liệu kiểm kê
            <select
              aria-label="Chọn nguyên liệu kiểm kê"
              className="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-2"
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
          <Button variant="primary" disabled={!ingredientId || actualQty === ''} onClick={() => void handleSubmitCount()}>
            Lưu phiếu kiểm kho
          </Button>
        </div>
      </Card>

      {docsQuery.isPending ? <Skeleton title="Đang tải phiếu kiểm" /> :
       docsQuery.isError ? <ErrorState description={docsQuery.error.message} onRetry={() => void docsQuery.refetch()} /> :
       !docsQuery.data.items.length ? <EmptyState title="Chưa có phiếu kiểm" description="Tạo phiếu kiểm ở trên." /> :
       <div className="grid gap-2">
         {docsQuery.data.items.map((d) => (
           <Card key={d.id}>
             <div className="flex items-center justify-between text-sm">
               <span>{d.code} · {d.reason ?? ''}</span>
               <Badge variant={d.status === 'POSTED' ? 'success' : 'warning'}>{d.status}</Badge>
             </div>
           </Card>
         ))}
       </div>}
    </main>
  );
}

export function AdminWastePage() {
  const query = useQuery({
    queryKey: ['admin-stock-docs', 'WASTE'],
    queryFn: ({ signal }) => adminService.listStockDocuments('WASTE', signal),
  });
  return (
    <main className="mx-auto grid max-w-5xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Xuất hủy</h1>
      {query.isPending ? <Skeleton title="Đang tải phiếu hủy" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.items.length ? <EmptyState title="Chưa có phiếu xuất hủy" description="Không có hao hụt ghi nhận." /> :
       <div className="grid gap-2">
         {query.data.items.map((d) => (
           <Card key={d.id}>
             <div className="flex items-center justify-between text-sm">
               <span>{d.code} · {d.reason ?? 'Hủy hàng'}</span>
               <Badge variant={d.status === 'POSTED' ? 'success' : 'warning'}>{d.status}</Badge>
             </div>
           </Card>
         ))}
       </div>}
    </main>
  );
}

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
    <main className="mx-auto grid max-w-5xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Nhà cung cấp</h1>
      {query.isPending ? <Skeleton title="Đang tải nhà cung cấp" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có nhà cung cấp" description="Thêm nhà cung cấp để theo dõi công nợ." /> :
       <div className="grid gap-2">
         {query.data.map((s) => (
           <Card key={s.id}>
             <div className="flex items-center justify-between text-sm">
               <div>
                 <p className="font-bold">{s.name}</p>
                 <p className="text-xs text-[var(--color-muted)]">Công nợ: {formatVnd(s.debt ?? 0)}</p>
               </div>
               {(s.debt ?? 0) > 0 && (
                 <Button size="sm" variant="primary" onClick={() => { setPaySupId(s.id); setAmount(s.debt ?? 0); }}>
                   Trả nợ
                 </Button>
               )}
             </div>
           </Card>
         ))}
       </div>}

      {paySupId !== null && (
        <Modal
          open
          title="Thanh toán công nợ NCC"
          onClose={() => setPaySupId(null)}
          footer={<Button variant="primary" onClick={() => void handlePay()}>Xác nhận chi trả</Button>}
        >
          <div className="grid gap-3">
            <MoneyInput label="Số tiền trả" value={amount} onChange={setAmount} />
            <label className="grid gap-1 text-sm font-medium">
              Nguồn tiền
              <select
                className="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-2"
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
    </main>
  );
}
