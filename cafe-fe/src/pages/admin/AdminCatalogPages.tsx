import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useBeforeUnload, useNavigate, useParams } from 'react-router';
import { Button, ConfirmDialog, EmptyState, ErrorState, Modal, Skeleton } from '../../components/ui';
import { ApiRequestError } from '../../services/http';
import { adminService } from '../../services/admin.service';
import type { AdminProductRow } from '../../types/admin';
import { formatVnd } from '../../utils/money';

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
                  <td><b>{p.name}</b></td>
                  <td>{p.categoryName}</td>
                  <td>{p.variants.map((v) => `${v.name}: ${formatVnd(v.price)}`).join(' · ')}</td>
                  <td><span className={`b ${p.status === 'ACTIVE' ? 'g' : 'y'}`}>{p.status}</span></td>
                  <td className="r">
                    <button type="button" className="btn s" aria-label={`Sửa món ${p.name}`} onClick={() => void navigate(`/admin/products/${p.id}`)}>
                      Sửa
                    </button>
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
    <>
      <div className="head">
        <h1>{initial ? `Sửa món ${initial.name}` : 'Thêm món mới'}</h1>
        <div className="row">
          <button type="button" className="btn" onClick={() => (dirty ? setConfirmLeave(true) : onBack())}>Quay lại</button>
          {staleConflict && (
            <button type="button" className="btn" onClick={() => void onReloadLatest()}>Tải bản mới</button>
          )}
          <button type="button" className="btn p" onClick={() => void handleSave()}>Lưu món</button>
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
    <>
      <div className="head">
        <h1>Danh mục</h1>
        <button type="button" className="btn p" onClick={() => setOpenAdd(true)}>Thêm danh mục</button>
      </div>
      <CatalogTabs current="categories" />
      {query.isPending ? <Skeleton title="Đang tải danh mục" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có danh mục" description="Thêm danh mục mới." /> :
       <section className="card col">
         {query.data.map((c) => (
           <div key={c.id} className="opt">
             <b>{c.name}</b>
             <span className={`b ${c.active ? 'g' : ''}`}>{c.active ? 'Đang dùng' : 'Ngừng'}</span>
           </div>
         ))}
       </section>}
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
  const query = useQuery({
    queryKey: ['admin-option-groups'],
    queryFn: ({ signal }) => adminService.listOptionGroups(signal),
  });
  return (
    <>
      <div className="head"><h1>Tùy chọn</h1></div>
      <CatalogTabs current="options" />
      {query.isPending ? <Skeleton title="Đang tải nhóm tùy chọn" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có nhóm tùy chọn" description="Chưa tạo nhóm tùy chọn nào." /> :
       <section className="card col">
         {query.data.map((g) => (
           <div key={g.id} className="opt">
             <b>{g.name} ({g.kind})</b>
             <span className={`b ${g.required ? 'y' : ''}`}>{g.required ? 'Bắt buộc' : 'Tùy chọn'}</span>
           </div>
         ))}
       </section>}
    </>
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
         !query.data.length ? <EmptyState title="Biến thể chưa có định lượng" description="Chưa cấu hình nguyên liệu cho biến thể này." /> :
         <pre className="note sm" style={{ overflowX: 'auto' }}>{JSON.stringify(query.data, null, 2)}</pre>}
      </section>
    </>
  );
}
