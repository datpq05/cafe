import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useBeforeUnload, useNavigate, useParams } from 'react-router';
import { Badge, Button, Card, ConfirmDialog, EmptyState, ErrorState, Input, Modal, Skeleton } from '../../components/ui';
import { ApiRequestError } from '../../services/http';
import { adminService } from '../../services/admin.service';
import type { AdminProductRow } from '../../types/admin';
import { formatVnd } from '../../utils/money';

export function AdminProductsPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const qc = useQueryClient();
  const [q, setQ] = useState('');

  const listQuery = useQuery({
    queryKey: ['admin-products', q],
    queryFn: ({ signal }) => adminService.listProducts({ q: q.trim() || undefined, size: 50 }, signal),
  });

  const categoriesQuery = useQuery({
    queryKey: ['admin-categories'],
    queryFn: ({ signal }) => adminService.listCategories(signal),
  });

  const editId = id && id !== 'new' ? Number(id) : null;
  const editQuery = useQuery({
    queryKey: ['admin-product', editId],
    queryFn: ({ signal }) => adminService.getProduct(editId!, signal),
    enabled: editId !== null && Number.isSafeInteger(editId) && editId > 0,
  });

  if (id) {
    if (editId && editQuery.isPending) {
      return <main className="mx-auto max-w-2xl p-4"><Skeleton title="Đang tải món" /></main>;
    }
    if (editId && editQuery.isError) {
      return <main className="mx-auto max-w-2xl p-4"><ErrorState description={editQuery.error.message} onRetry={() => void editQuery.refetch()} /></main>;
    }
    const product = editId ? editQuery.data : undefined;
    return (
      <ProductForm
        key={`${id}-${product?.version ?? 0}`}
        initial={product}
        categories={categoriesQuery.data ?? []}
        onSaved={async () => {
          await qc.invalidateQueries({ queryKey: ['admin-products'] });
          void navigate('/admin/products');
        }}
        onReloadLatest={async () => {
          await qc.invalidateQueries({ queryKey: ['admin-product', editId] });
        }}
        onBack={() => void navigate('/admin/products')}
      />
    );
  }

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <div className="flex items-center justify-between">
        <h1 className="font-serif text-2xl font-bold">Món</h1>
        <Button variant="primary" onClick={() => void navigate('/admin/products/new')}>Thêm món mới</Button>
      </div>
      <Input label="Tìm món" value={q} onChange={(e) => setQ(e.target.value)} />

      {listQuery.isPending ? (
        <Skeleton title="Đang tải danh sách món" />
      ) : listQuery.isError ? (
        <ErrorState description={listQuery.error.message} onRetry={() => void listQuery.refetch()} />
      ) : !listQuery.data.items.length ? (
        <EmptyState title="Chưa có món" description="Bấm Thêm món mới để tạo." />
      ) : (
        <div className="grid gap-3 md:grid-cols-2">
          {listQuery.data.items.map((p) => (
            <Card key={p.id}>
              <div className="flex items-center justify-between gap-2 text-sm">
                <div>
                  <p className="font-bold">{p.name} ({p.sku})</p>
                  <p className="text-xs text-[var(--color-muted)]">{p.categoryName}</p>
                  <p className="text-xs">
                    {p.variants.map((v) => `${v.name}: ${formatVnd(v.price)}`).join(' · ')}
                  </p>
                </div>
                <div className="grid justify-items-end gap-1">
                  <Badge variant={p.status === 'ACTIVE' ? 'success' : 'warning'}>{p.status}</Badge>
                  <Button size="sm" variant="secondary" onClick={() => void navigate(`/admin/products/${p.id}`)}>
                    Sửa
                  </Button>
                </div>
              </div>
            </Card>
          ))}
        </div>
      )}
    </main>
  );
}

function ProductForm({
  initial,
  categories,
  onSaved,
  onReloadLatest,
  onBack,
}: {
  initial?: AdminProductRow;
  categories: { id: number; name: string }[];
  onSaved: () => Promise<void>;
  onReloadLatest: () => Promise<void>;
  onBack: () => void;
}) {
  const [name, setName] = useState(initial?.name ?? '');
  const [sku, setSku] = useState(initial?.sku ?? '');
  const [categoryId, setCategoryId] = useState(initial?.categoryId ?? categories[0]?.id ?? 1);
  const [price, setPrice] = useState(initial?.variants[0]?.price ?? 45000);
  const [dirty, setDirty] = useState(false);
  const [confirmLeave, setConfirmLeave] = useState(false);
  const [staleConflict, setStaleConflict] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  useBeforeUnload((e) => {
    if (dirty) e.preventDefault();
  });

  async function handleSave() {
    setErrorMsg('');
    setStaleConflict(false);
    try {
      const payload = {
        sku: sku.trim(),
        name: name.trim(),
        categoryId,
        status: initial?.status ?? 'ACTIVE',
        station: 'BAR',
        sellDineIn: true,
        sellTakeaway: true,
        version: initial?.version,
        variants: [{ id: initial?.variants[0]?.id, name: initial?.variants[0]?.name ?? 'M', price, active: true }],
      };
      if (initial) {
        await adminService.updateProduct(initial.id, payload);
      } else {
        await adminService.createProduct(payload);
      }
      setDirty(false);
      await onSaved();
    } catch (err) {
      if (err instanceof ApiRequestError && err.code === 'STALE_DATA') {
        setStaleConflict(true);
        setErrorMsg('Dữ liệu món vừa bị người khác sửa. Hãy tải bản mới nhất trước khi lưu đè.');
      } else {
        setErrorMsg(err instanceof Error ? err.message : 'Không lưu được món.');
      }
    }
  }

  return (
    <main className="mx-auto grid max-w-lg gap-4 p-4">
      <div className="flex items-center justify-between">
        <h1 className="font-serif text-2xl font-bold">{initial ? `Sửa món ${initial.name}` : 'Thêm món mới'}</h1>
        <Button variant="ghost" onClick={() => (dirty ? setConfirmLeave(true) : onBack())}>Quay lại</Button>
      </div>
      <Card>
        <div className="grid gap-3">
          <Input label="Mã SKU" value={sku} onChange={(e) => { setSku(e.target.value); setDirty(true); }} />
          <Input label="Tên món" value={name} onChange={(e) => { setName(e.target.value); setDirty(true); }} />
          <label className="grid gap-1 text-sm font-medium">
            Danh mục
            <select
              className="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-2"
              value={categoryId}
              onChange={(e) => { setCategoryId(Number(e.target.value)); setDirty(true); }}
            >
              {categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
          </label>
          <Input label="Giá bán cỡ chuẩn (VND)" type="number" value={String(price)} onChange={(e) => { setPrice(Number(e.target.value) || 0); setDirty(true); }} />
          {errorMsg && <p role="alert" className="text-sm text-[var(--color-danger)]">{errorMsg}</p>}
          <div className="flex gap-2">
            <Button variant="primary" onClick={() => void handleSave()}>Lưu món</Button>
            {staleConflict && (
              <Button variant="secondary" onClick={() => void onReloadLatest()}>Tải bản mới</Button>
            )}
          </div>
        </div>
      </Card>
      <ConfirmDialog
        open={confirmLeave}
        title="Rời biểu mẫu chưa lưu?"
        description="Các thay đổi chưa lưu sẽ bị mất nếu bạn rời trang."
        confirmLabel="Rời trang"
        cancelLabel="Ở lại"
        onConfirm={onBack}
        onCancel={() => setConfirmLeave(false)}
      />
    </main>
  );
}

export function AdminCategoriesPage() {
  const qc = useQueryClient();
  const [name, setName] = useState('');
  const [openAdd, setOpenAdd] = useState(false);

  const query = useQuery({
    queryKey: ['admin-categories'],
    queryFn: ({ signal }) => adminService.listCategories(signal),
  });

  async function handleAdd() {
    if (!name.trim()) return;
    await adminService.createCategory({ name: name.trim(), displayOrder: (query.data?.length ?? 0) + 1, active: true });
    setName('');
    setOpenAdd(false);
    await qc.invalidateQueries({ queryKey: ['admin-categories'] });
  }

  return (
    <main className="mx-auto grid max-w-4xl gap-4 p-4">
      <div className="flex items-center justify-between">
        <h1 className="font-serif text-2xl font-bold">Danh mục</h1>
        <Button variant="primary" onClick={() => setOpenAdd(true)}>Thêm danh mục</Button>
      </div>
      {query.isPending ? <Skeleton title="Đang tải danh mục" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có danh mục" description="Thêm danh mục mới." /> :
       <div className="grid gap-2">
         {query.data.map((c) => (
           <Card key={c.id}>
             <div className="flex items-center justify-between text-sm">
               <span className="font-semibold">{c.name}</span>
               <Badge variant={c.active ? 'success' : 'neutral'}>{c.active ? 'Đang dùng' : 'Ngừng'}</Badge>
             </div>
           </Card>
         ))}
       </div>}
      {openAdd && (
        <Modal open title="Thêm danh mục" onClose={() => setOpenAdd(false)} footer={<Button variant="primary" onClick={() => void handleAdd()}>Lưu</Button>}>
          <Input label="Tên danh mục" value={name} onChange={(e) => setName(e.target.value)} />
        </Modal>
      )}
    </main>
  );
}

export function AdminOptionsPage() {
  const query = useQuery({
    queryKey: ['admin-option-groups'],
    queryFn: ({ signal }) => adminService.listOptionGroups(signal),
  });
  return (
    <main className="mx-auto grid max-w-4xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Tùy chọn</h1>
      {query.isPending ? <Skeleton title="Đang tải nhóm tùy chọn" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có nhóm tùy chọn" description="Chưa tạo nhóm tùy chọn nào." /> :
       <div className="grid gap-2">
         {query.data.map((g) => (
           <Card key={g.id}>
             <div className="flex items-center justify-between text-sm">
               <span className="font-semibold">{g.name} ({g.kind})</span>
               <Badge variant={g.required ? 'warning' : 'neutral'}>{g.required ? 'Bắt buộc' : 'Tùy chọn'}</Badge>
             </div>
           </Card>
         ))}
       </div>}
    </main>
  );
}

export function AdminRecipesPage() {
  const [variantId, setVariantId] = useState(1);
  const query = useQuery({
    queryKey: ['admin-variant-recipe', variantId],
    queryFn: ({ signal }) => adminService.getVariantRecipe(variantId, signal),
    enabled: variantId > 0,
  });
  return (
    <main className="mx-auto grid max-w-4xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Công thức</h1>
      <Input label="Mã biến thể sản phẩm (variantId)" type="number" value={String(variantId)} onChange={(e) => setVariantId(Math.max(1, Number(e.target.value) || 1))} />
      {query.isPending ? <Skeleton title="Đang tải công thức" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Biến thể chưa có định lượng" description="Chưa cấu hình nguyên liệu cho biến thể này." /> :
       <Card><pre className="text-xs">{JSON.stringify(query.data, null, 2)}</pre></Card>}
    </main>
  );
}
