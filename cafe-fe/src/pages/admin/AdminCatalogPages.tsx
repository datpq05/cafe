import { useState } from 'react';
import { useIsMutating, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useBeforeUnload, useNavigate, useParams } from 'react-router';
import { Button, ConfirmDialog, EmptyState, ErrorState, ImageUpload, Modal, Skeleton } from '../../components/ui';
import { ApiRequestError } from '../../services/http';
import { adminService } from '../../services/admin.service';
import { catalogService } from '../../services/admin/catalog.service';
import type { AdminProductRow } from '../../types/admin';
import type { OptionValue, OptionValueInput, ProductStatus, RecipeInput } from '../../types/admin-catalog';
import { formatVnd } from '../../utils/money';
import { ingredientUnitLabel, recipeChannelLabel, selectionModeLabel } from '../../utils/labels';
import { imageUrl as optimizedImageUrl } from '../../utils/image';

function CatalogTabs({ current }: { current: 'categories' | 'options' }) {
  return (
    <nav className="seg" aria-label="Danh mục và topping">
      <Link to="/admin/categories" aria-current={current === 'categories' ? 'page' : undefined}>Danh mục</Link>
      <Link to="/admin/options" aria-current={current === 'options' ? 'page' : undefined}>Topping và tùy chọn</Link>
    </nav>
  );
}

export function AdminProductsPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const qc = useQueryClient();
  const [q, setQ] = useState('');
  const [catFilter, setCatFilter] = useState<number | null>(null);
  const [actionError, setActionError] = useState('');
  const productAction = useMutation({
    mutationFn: ({ id: productId, status }: { id: number; status?: ProductStatus }) =>
      status ? catalogService.status(productId, status) : catalogService.duplicate(productId),
    onSuccess: () => { setActionError(''); void qc.invalidateQueries({ queryKey: ['admin-products'] }); },
    onError: (error) => setActionError(error.message),
  });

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
      return <Skeleton title="Đang tải món" />;
    }
    if (editId && editQuery.isError) {
      return <ErrorState description={editQuery.error.message} onRetry={() => void editQuery.refetch()} />;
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

  const items = (listQuery.data?.items ?? []).filter((p) => catFilter === null || p.categoryId === catFilter);

  return (
    <>
      <div className="head">
        <h1>Món</h1>
        <div className="row">
          <button type="button" className="btn p" onClick={() => void navigate('/admin/products/new')}>Thêm món mới</button>
        </div>
      </div>
      <div className="row">
        <input
          className="in grow"
          style={{ minWidth: 220 }}
          aria-label="Tìm món"
          placeholder="Tên hoặc mã món"
          value={q}
          onChange={(e) => setQ(e.target.value)}
        />
        {!!categoriesQuery.data?.length && (
          <div className="seg" role="group" aria-label="Lọc theo danh mục">
            <button type="button" aria-pressed={catFilter === null} onClick={() => setCatFilter(null)}>Tất cả</button>
            {categoriesQuery.data.map((c) => (
              <button key={c.id} type="button" aria-pressed={catFilter === c.id} onClick={() => setCatFilter(c.id)}>{c.name}</button>
            ))}
          </div>
        )}
      </div>
      {actionError && <p role="alert">{actionError}</p>}

      {listQuery.isPending ? (
        <Skeleton title="Đang tải danh sách món" />
      ) : listQuery.isError ? (
        <ErrorState description={listQuery.error.message} onRetry={() => void listQuery.refetch()} />
      ) : !items.length ? (
        <EmptyState title="Chưa có món" description="Bấm Thêm món mới để tạo." />
      ) : (
        <section className="card tw">
          <table className="grid-t" style={{ minWidth: 760 }}>
            <thead>
              <tr>
                <th>Mã</th>
                <th>Tên món</th>
                <th>Danh mục</th>
                <th>Giá bán</th>
                <th>Trạng thái</th>
                <th><span className="sr-only">Thao tác</span></th>
              </tr>
            </thead>
            <tbody>
              {items.map((p) => (
                <tr key={p.id}>
                  <td className="mut">{p.sku}</td>
                  <td><div className="row">{(p as AdminProductRow & { imageUrl?: string | null }).imageUrl
                    ? <img src={optimizedImageUrl((p as AdminProductRow & { imageUrl?: string | null }).imageUrl, { w: 48, h: 48 }) ?? undefined} alt={p.name} width={48} height={48} loading="lazy" style={{ objectFit: 'cover' }} />
                    : <span aria-hidden="true" style={{ width: 48, height: 48, background: 'var(--color-pill)' }} />}<b>{p.name}</b></div></td>
                  <td>{p.categoryName}</td>
                  <td>{p.variants.map((v) => `${v.name}: ${formatVnd(v.price)}`).join(' · ')}</td>
                  <td><label className="f">Trạng thái {p.name}
                    <select className="in" value={p.status} disabled={productAction.isPending} onChange={(e) => productAction.mutate({ id: p.id, status: e.target.value as ProductStatus })}>
                      <option value="ACTIVE">Đang bán</option><option value="SOLD_OUT">Tạm hết</option><option value="INACTIVE">Ngừng bán</option>
                    </select>
                  </label></td>
                  <td className="r">
                    <button type="button" className="btn s" aria-label={`Sửa món ${p.name}`} onClick={() => void navigate(`/admin/products/${p.id}`)}>
                      Sửa
                    </button>
                    <button type="button" className="btn s" disabled={productAction.isPending} onClick={() => productAction.mutate({ id: p.id })}>Nhân bản {p.name}</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      )}
      <p className="note">Món đã có đơn thì chỉ ngừng bán, không xóa, để báo cáo cũ giữ đúng số liệu.</p>
    </>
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
  const full = initial as (AdminProductRow & { imageUrl?: string | null; description?: string | null; calories?: number | null; station?: string; sellDineIn?: boolean; sellTakeaway?: boolean; autoSoldOut?: boolean; availableFrom?: string | null; availableTo?: string | null; updatedAt?: string; optionGroupIds?: number[] }) | undefined;
  const [availableFrom, setAvailableFrom] = useState(full?.availableFrom ?? '');
  const [availableTo, setAvailableTo] = useState(full?.availableTo ?? '');
  const [imageUrl, setImageUrl] = useState(full?.imageUrl ?? '');
  const uploading = useIsMutating({ mutationKey: ['catalog-media-upload'] }) > 0;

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
        description: full?.description,
        imageUrl: imageUrl || null,
        calories: full?.calories,
        badge: initial?.badge,
        station: full?.station ?? 'BAR',
        sellDineIn: full?.sellDineIn ?? true,
        sellTakeaway: full?.sellTakeaway ?? true,
        autoSoldOut: full?.autoSoldOut ?? true,
        availableFrom: availableFrom || null,
        availableTo: availableTo || null,
        updatedAt: full?.updatedAt,
        optionGroupIds: full?.optionGroupIds,
        version: initial?.version,
        variants: initial?.variants.length ? initial.variants.map((variant, i) => i === 0 ? { ...variant, price } : variant) : [{ name: 'M', price, active: true }],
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
    <>
      <div className="head">
        <h1>{initial ? `Sửa món ${initial.name}` : 'Thêm món mới'}</h1>
        <div className="row">
          <button type="button" className="btn" onClick={() => (dirty ? setConfirmLeave(true) : onBack())}>Quay lại</button>
          {staleConflict && (
            <button type="button" className="btn" onClick={() => void onReloadLatest()}>Tải bản mới</button>
          )}
          <button type="button" className="btn p" disabled={uploading} onClick={() => void handleSave()}>Lưu món</button>
        </div>
      </div>
      <section className="card col">
        <h2>Thông tin</h2>
        <div className="fg">
          <label className="f">Mã SKU
            <input className="in" value={sku} onChange={(e) => { setSku(e.target.value); setDirty(true); }} />
          </label>
          <label className="f">Tên món
            <input className="in" value={name} onChange={(e) => { setName(e.target.value); setDirty(true); }} />
          </label>
          <label className="f">Danh mục
            <select className="in" value={categoryId} onChange={(e) => { setCategoryId(Number(e.target.value)); setDirty(true); }}>
              {categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
          </label>
          <label className="f">Giá bán cỡ chuẩn (VND)
            <input className="in num" type="number" value={String(price)} onChange={(e) => { setPrice(Number(e.target.value) || 0); setDirty(true); }} />
          </label>
          <label className="f">Bán từ giờ<input className="in" type="time" step="0.000001" value={availableFrom} onChange={(e) => { setAvailableFrom(e.target.value); setDirty(true); }} /></label>
          <label className="f">Bán đến giờ<input className="in" type="time" step="0.000001" value={availableTo} onChange={(e) => { setAvailableTo(e.target.value); setDirty(true); }} /></label>
          <ImageUpload label="Ảnh món" kind="PRODUCT" value={imageUrl || null} onChange={url => { setImageUrl(url ?? ''); setDirty(true); }} />
        </div>
        {errorMsg && <p role="alert" className="bad">{errorMsg}</p>}
      </section>
      <ConfirmDialog
        open={confirmLeave}
        title="Rời biểu mẫu chưa lưu?"
        description="Các thay đổi chưa lưu sẽ bị mất nếu bạn rời trang."
        confirmLabel="Rời trang"
        cancelLabel="Ở lại"
        onConfirm={onBack}
        onCancel={() => setConfirmLeave(false)}
      />
    </>
  );
}

export function AdminCategoriesPage() {
  const qc = useQueryClient();
  const [name, setName] = useState('');
  const [openAdd, setOpenAdd] = useState(false);
  const [error, setError] = useState('');
  const [editing, setEditing] = useState<{ id: number; name: string; description: string; imageUrl: string | null; active: boolean | undefined; displayOrder: number | undefined } | null>(null);
  const uploading = useIsMutating({ mutationKey: ['catalog-media-upload'] }) > 0;
  const update = useMutation({
    mutationFn: () => {
      if (!editing || typeof editing.active !== 'boolean' || typeof editing.displayOrder !== 'number') throw new Error('Thiếu trạng thái hoặc thứ tự danh mục.');
      return catalogService.updateCategory(editing.id, { name: editing.name.trim(), description: editing.description || null, imageUrl: editing.imageUrl, active: editing.active, displayOrder: editing.displayOrder });
    },
    onSuccess: () => { setEditing(null); setError(''); void qc.invalidateQueries({ queryKey: ['admin-categories'] }); void qc.invalidateQueries({ queryKey: ['menu', 'categories'] }); },
    onError: err => setError(err.message),
  });
  const reorder = useMutation({
    mutationFn: catalogService.reorder,
    onSuccess: () => { setError(''); void qc.invalidateQueries({ queryKey: ['admin-categories'] }); },
    onError: (err) => setError(err.message),
  });

  const query = useQuery({
    queryKey: ['admin-categories'],
    queryFn: ({ signal }) => adminService.listCategories(signal),
  });

  async function handleAdd() {
    if (!name.trim()) return;
    try {
      await adminService.createCategory({ name: name.trim(), displayOrder: (query.data?.length ?? 0) + 1, active: true });
      setName('');
      setOpenAdd(false);
      setError('');
      await qc.invalidateQueries({ queryKey: ['admin-categories'] });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Không lưu được danh mục.');
    }
  }

  return (
    <>
      <div className="head">
        <h1>Danh mục</h1>
        <button type="button" className="btn p" onClick={() => setOpenAdd(true)}>Thêm danh mục</button>
      </div>
      <CatalogTabs current="categories" />
      {error && <p role="alert">{error}</p>}
      {query.isPending ? <Skeleton title="Đang tải danh mục" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có danh mục" description="Thêm danh mục mới." /> :
       <section className="card col">
         {query.data.map((c, index) => (
           <div key={c.id} className="opt">
              <b>{c.name}</b>
              <button type="button" className="btn s" onClick={() => {
                const category = c as typeof c & { description?: string | null; imageUrl?: string | null; active?: boolean; displayOrder?: number };
                setError('');
                setEditing({ id: c.id, name: c.name, description: category.description ?? '', imageUrl: category.imageUrl ?? null, active: category.active, displayOrder: category.displayOrder });
              }}>Sửa {c.name}</button>
             {[-1, 1].map((direction) => <button type="button" className="btn s" key={direction} disabled={reorder.isPending || index + direction < 0 || index + direction >= query.data.length} aria-label={`${direction < 0 ? 'Lên' : 'Xuống'} ${c.name}`} onClick={() => {
               const ids = query.data.map((item) => item.id);
               [ids[index], ids[index + direction]] = [ids[index + direction], ids[index]];
               reorder.mutate(ids);
             }}>{direction < 0 ? 'Lên' : 'Xuống'}</button>)}
           </div>
         ))}
       </section>}
      {editing && <Modal open title="Sửa danh mục" onClose={() => setEditing(null)} footer={<Button variant="primary" disabled={uploading || update.isPending || typeof editing.active !== 'boolean' || typeof editing.displayOrder !== 'number' || !editing.name.trim()} onClick={() => update.mutate()}>Lưu</Button>}>
        <label className="f">Tên danh mục<input className="in" value={editing.name} onChange={e => setEditing({ ...editing, name: e.target.value })} /></label>
        <label className="f">Mô tả<textarea className="in" value={editing.description} onChange={e => setEditing({ ...editing, description: e.target.value })} /></label>
        <ImageUpload label="Ảnh danh mục" kind="CATEGORY" value={editing.imageUrl} onChange={url => setEditing(current => current && { ...current, imageUrl: url })} />
        <label className="f"><input type="checkbox" checked={editing.active ?? false} disabled={typeof editing.active !== 'boolean'} onChange={e => setEditing({ ...editing, active: e.target.checked })} /> Hiển thị</label>
        {(typeof editing.active !== 'boolean' || typeof editing.displayOrder !== 'number') && <p className="note">Chưa thể lưu: máy chủ chưa cung cấp trạng thái hiển thị và thứ tự danh mục.</p>}
        {error && <p role="alert">{error}</p>}
      </Modal>}
      {openAdd && (
        <Modal open title="Thêm danh mục" onClose={() => setOpenAdd(false)} footer={<Button variant="primary" onClick={() => void handleAdd()}>Lưu</Button>}>
          <label className="f">Tên danh mục
            <input className="in" value={name} onChange={(e) => setName(e.target.value)} />
          </label>
        </Modal>
      )}
    </>
  );
}

export function AdminOptionsPage() {
  const qc = useQueryClient();
  const [groupId, setGroupId] = useState<number | null>(null);
  const [groupName, setGroupName] = useState('');
  const [error, setError] = useState('');
  const query = useQuery({
    queryKey: ['admin-option-groups'],
    queryFn: ({ signal }) => adminService.listOptionGroups(signal),
  });
  const selected = query.data?.find((group) => group.id === groupId);
  const update = useMutation({
    mutationFn: () => catalogService.updateGroup(selected!.id, { name: groupName, kind: selected!.kind, minSelect: selected!.minSelect, maxSelect: selected!.maxSelect ?? 1 }),
    onSuccess: () => { setGroupId(null); setError(''); void qc.invalidateQueries({ queryKey: ['admin-option-groups'] }); },
    onError: (err) => setError(err.message),
  });
  return (
    <>
      <div className="head"><h1>Tùy chọn</h1></div>
      <CatalogTabs current="options" />
      {error && <p role="alert">{error}</p>}
      {query.isPending ? <Skeleton title="Đang tải nhóm tùy chọn" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có nhóm tùy chọn" description="Chưa tạo nhóm tùy chọn nào." /> :
       <section className="card col">
         {query.data.map((g) => (
           <div key={g.id} className="opt">
              <b>{g.name} ({selectionModeLabel(g.kind)})</b>
              <span className={`b ${g.minSelect > 0 ? 'y' : ''}`}>{g.minSelect > 0 ? 'Bắt buộc' : 'Tùy chọn'}</span>
              <button type="button" className="btn s" onClick={() => { setGroupId(g.id); setGroupName(g.name); }}>Sửa {g.name}</button>
              <OptionValues groupId={g.id} />
           </div>
         ))}
        </section>}
      {selected && <Modal open title="Sửa nhóm tùy chọn" onClose={() => setGroupId(null)} footer={<Button variant="primary" disabled={update.isPending} onClick={() => update.mutate()}>Lưu</Button>}>
        <label className="f">Tên nhóm<input className="in" value={groupName} onChange={(e) => setGroupName(e.target.value)} /></label>
      </Modal>}
    </>
  );
}

function OptionValues({ groupId }: { groupId: number }) {
  const qc = useQueryClient();
  const [editing, setEditing] = useState<OptionValueInput | null>(null);
  const [editId, setEditId] = useState<number | null>(null);
  const [recipeId, setRecipeId] = useState<number | null>(null);
  const [error, setError] = useState('');
  const query = useQuery({ queryKey: ['admin-option-values', groupId], queryFn: ({ signal }) => catalogService.values(groupId, signal) });
  const save = useMutation({
    mutationFn: (data: OptionValueInput) => editId === null ? catalogService.createValue(data) : catalogService.updateValue(editId, data),
    onSuccess: () => { setEditing(null); setError(''); void qc.invalidateQueries({ queryKey: ['admin-option-values', groupId] }); },
    onError: (err) => setError(err.message),
  });
  function edit(value?: OptionValue) {
    setEditId(value?.id ?? null);
    setEditing(value ? { groupId: value.groupId, name: value.name, price: value.price, isDefault: value.isDefault, available: value.available, displayOrder: value.displayOrder } : { groupId, name: '', price: 0, isDefault: false, available: true, displayOrder: 0 });
  }
  return <div className="col">
    {error && <p role="alert">{error}</p>}
    {query.isPending ? <Skeleton title="Đang tải tùy chọn" /> : query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> : !query.data.length ? <p>Chưa có giá trị tùy chọn.</p> : query.data.map((value) => <div className="row" key={value.id}>
      <span>{value.name} · {formatVnd(value.price)} · {value.available ? 'Đang dùng' : 'Tạm ngưng'}</span>
      <button type="button" className="btn s" onClick={() => edit(value)}>Sửa {value.name}</button>
      <button type="button" className="btn s" onClick={() => setRecipeId(value.id)}>Công thức {value.name}</button>
    </div>)}
    <button type="button" className="btn s" onClick={() => edit()}>Thêm giá trị</button>
    {editing && <Modal open title={editId === null ? 'Thêm giá trị' : 'Sửa giá trị'} onClose={() => setEditing(null)} footer={<Button variant="primary" disabled={save.isPending} onClick={() => save.mutate(editing)}>Lưu</Button>}>
      <label className="f">Tên tùy chọn<input className="in" value={editing.name} onChange={(e) => setEditing({ ...editing, name: e.target.value })} /></label>
      <label className="f">Giá thêm (VND)<input className="in" type="number" min="0" value={editing.price} onChange={(e) => setEditing({ ...editing, price: Number(e.target.value) })} /></label>
      <label className="f">Thứ tự<input className="in" type="number" value={editing.displayOrder} onChange={(e) => setEditing({ ...editing, displayOrder: Number(e.target.value) })} /></label>
      <label className="f"><input type="checkbox" checked={editing.isDefault} onChange={(e) => setEditing({ ...editing, isDefault: e.target.checked })} /> Mặc định</label>
      <label className="f"><input type="checkbox" checked={editing.available} onChange={(e) => setEditing({ ...editing, available: e.target.checked })} /> Đang dùng</label>
    </Modal>}
    {recipeId !== null && <OptionRecipeEditor id={recipeId} onClose={() => setRecipeId(null)} />}
  </div>;
}

function OptionRecipeEditor({ id, onClose }: { id: number; onClose: () => void }) {
  const qc = useQueryClient();
  const query = useQuery({ queryKey: ['admin-option-recipe', id], queryFn: ({ signal }) => catalogService.recipe(id, signal) });
  const [draft, setDraft] = useState<RecipeInput | null>(null);
  const [error, setError] = useState('');
  const [confirmSave, setConfirmSave] = useState(false);
  const save = useMutation({
    mutationFn: (data: RecipeInput) => catalogService.saveRecipe(id, data),
    onSuccess: () => { void qc.invalidateQueries({ queryKey: ['admin-option-recipe', id] }); onClose(); },
    onError: (err) => setError(err.message),
  });
  const data = draft ?? (query.data && { items: query.data.items.map(({ ingredientId, quantity }) => ({ ingredientId, quantity })), scales: query.data.scales.map(({ ingredientId, percent }) => ({ ingredientId, percent })) });
  return <><Modal open title="Công thức tùy chọn" onClose={onClose} footer={<Button variant="primary" disabled={!data || save.isPending} onClick={() => setConfirmSave(true)}>Lưu công thức</Button>}>
    {error && <p role="alert">{error}</p>}
    {query.isPending ? <Skeleton title="Đang tải công thức" /> : query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> : data && <>
      {!data.items.length && !data.scales.length && <p>Chưa có nguyên liệu hoặc tỷ lệ.</p>}
      {data.items.map((line, i) => <div className="row" key={`item-${i}`}>
        <label className="f">Mã nguyên liệu<input className="in" type="number" value={line.ingredientId} onChange={(e) => setDraft({ ...data, items: data.items.map((v, n) => n === i ? { ...v, ingredientId: Number(e.target.value) } : v) })} /></label>
        <label className="f">Định lượng<input className="in" type="number" step="0.001" value={line.quantity} onChange={(e) => setDraft({ ...data, items: data.items.map((v, n) => n === i ? { ...v, quantity: Number(e.target.value) } : v) })} /></label>
        <button type="button" className="btn s" onClick={() => setDraft({ ...data, items: data.items.filter((_, n) => n !== i) })}>Bỏ nguyên liệu {i + 1}</button>
      </div>)}
      <button type="button" className="btn s" onClick={() => setDraft({ ...data, items: [...data.items, { ingredientId: 0, quantity: 1 }] })}>Thêm nguyên liệu</button>
      {data.scales.map((line, i) => <div className="row" key={`scale-${i}`}>
        <label className="f">Mã nguyên liệu tỷ lệ<input className="in" type="number" value={line.ingredientId} onChange={(e) => setDraft({ ...data, scales: data.scales.map((v, n) => n === i ? { ...v, ingredientId: Number(e.target.value) } : v) })} /></label>
        <label className="f">Tỷ lệ (%)<input className="in" type="number" value={line.percent} onChange={(e) => setDraft({ ...data, scales: data.scales.map((v, n) => n === i ? { ...v, percent: Number(e.target.value) } : v) })} /></label>
        <button type="button" className="btn s" onClick={() => setDraft({ ...data, scales: data.scales.filter((_, n) => n !== i) })}>Bỏ tỷ lệ {i + 1}</button>
      </div>)}
      <button type="button" className="btn s" onClick={() => setDraft({ ...data, scales: [...data.scales, { ingredientId: 0, percent: 100 }] })}>Thêm tỷ lệ</button>
    </>}
  </Modal>
  <ConfirmDialog open={confirmSave} title="Thay thế công thức?" description="Công thức mới sẽ thay thế toàn bộ nguyên liệu và tỷ lệ hiện tại." confirmLabel="Lưu công thức" cancelLabel="Quay lại" onCancel={() => setConfirmSave(false)} onConfirm={() => { setConfirmSave(false); if (data) save.mutate(data); }} />
  </>;
}

export function AdminRecipesPage() {
  const [variantId, setVariantId] = useState(1);
  const query = useQuery({
    queryKey: ['admin-variant-recipe', variantId],
    queryFn: ({ signal }) => catalogService.variantRecipe(variantId, signal),
    enabled: variantId > 0,
  });
  return (
    <>
      <div className="head">
        <div>
          <h1>Công thức</h1>
          <p className="mut">Bán một ly sẽ tự trừ các nguyên liệu trong công thức.</p>
        </div>
      </div>
      <section className="card col">
        <label className="f" style={{ maxWidth: 320 }}>Mã biến thể sản phẩm (variantId)
          <input className="in" type="number" value={String(variantId)} onChange={(e) => setVariantId(Math.max(1, Number(e.target.value) || 1))} />
        </label>
        {query.isPending ? <Skeleton title="Đang tải công thức" /> :
         query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
         <>
           <h2>{query.data.productName} · {query.data.variantName}</h2>
           <p>Giá bán: {formatVnd(query.data.price)}</p>
           {!query.data.items.length ? <EmptyState title="Biến thể chưa có định lượng" description="Chưa cấu hình nguyên liệu cho biến thể này." /> :
             <div className="tw"><table className="grid-t"><thead><tr><th>Nguyên liệu</th><th>Định lượng</th><th>Áp dụng</th><th>Giá vốn</th></tr></thead><tbody>
               {query.data.items.map((item) => <tr key={item.id}><td>{item.ingredientName}</td><td>{item.quantity} {ingredientUnitLabel(item.unit)}</td><td>{recipeChannelLabel(item.appliesTo)}</td><td>{formatVnd(item.lineCost)}</td></tr>)}
             </tbody></table></div>}
           <div className="two">{(['dineIn', 'takeaway'] as const).map((channel) => <div className="card" key={channel}>
             <h3>{channel === 'dineIn' ? 'Tại chỗ' : 'Mang đi'}</h3>
             <p>Tổng vốn: {formatVnd(query.data[`${channel}Cost`])}</p>
             <p>Tỷ lệ vốn: {query.data[`${channel}CostPercent`] == null ? '—' : `${query.data[`${channel}CostPercent`]}%`}</p>
             <p>Lãi gộp: {formatVnd(query.data[`${channel}GrossProfit`])}</p>
           </div>)}</div>
         </>}
      </section>
    </>
  );
}
