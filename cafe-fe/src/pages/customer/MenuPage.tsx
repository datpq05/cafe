import { useEffect, useState } from 'react';
import { Outlet, useLocation, useNavigate, useSearchParams } from 'react-router';
import { SlidersHorizontal } from 'lucide-react';
import { Header } from '../../components/Header';
import { Drawer, EmptyState, ErrorState, Modal, Pagination, Skeleton, Toast } from '../../components/ui';
import { CartContents } from '../../features/menu/CartContents';
import { ProductGrid } from '../../features/menu/ProductGrid';
import { useCartPreview, useCategories, useProducts } from '../../features/menu/queries';
import { isShownError } from '../../features/menu/errors';
import { useCart } from '../../stores/cart';
import { formatVnd } from '../../utils/money';

function nonnegative(value: string | null, fallback: number) {
  const n = Number(value);
  return value && Number.isSafeInteger(n) && n >= 0 ? n : fallback;
}
export function MenuPage() {
  const [params, setParams] = useSearchParams();
  const { search } = useLocation();
  const navigate = useNavigate();
  const q = params.get('q') ?? '';
  const categoryId = nonnegative(params.get('categoryId'), 0);
  const page = nonnegative(params.get('page'), 0);
  const size = Math.max(1, Math.min(100, nonnegative(params.get('size'), 20)));
  const categories = useCategories();
  const products = useProducts({ q: q.trim() || undefined, categoryId: categoryId || undefined, page, size });
  const cart = useCartPreview();
  const add = useCart(state => state.add);
  const [drawer, setDrawer] = useState(false);
  const [filter, setFilter] = useState(false);
  const [added, setAdded] = useState('');
  useEffect(() => {
    if (!added) return;
    const timer = window.setTimeout(() => setAdded(''), 2500);
    return () => clearTimeout(timer);
  }, [added]);
  const update = (name: string, value: string) => {
    const next = new URLSearchParams(params);
    if (name !== 'page') next.delete('page');
    if (value) next.set(name, value); else next.delete(name);
    setParams(next, { replace: name === 'q' });
  };
  const categoryButtons = [{ id: 0, name: 'Tất cả' }, ...(categories.data ?? [])].map(category =>
    <button type="button" key={category.id} aria-pressed={category.id === categoryId}
      onClick={() => { update('categoryId', category.id ? String(category.id) : ''); setFilter(false); }}>{category.name}</button>);
  const result = products.data;
  const error = products.error;
  const showError = isShownError(error);
  return <>
    <Header cartCount={cart.quantity} onOpenCart={() => setDrawer(true)} />
    <main className="ph">
      <div className="scr">
        <h1>Thực đơn</h1>
        <div className="row" style={{ flexWrap: 'nowrap', alignItems: 'flex-end' }}>
          <label className="f grow">Tìm món
            <input className="in" type="search" placeholder="Nhập tên món" value={q} onChange={event => update('q', event.target.value)} />
          </label>
          <button type="button" className="back" aria-label="Lọc danh mục" onClick={() => setFilter(true)}><SlidersHorizontal aria-hidden="true" /></button>
        </div>
        {isShownError(categories.error) ? <ErrorState title="Không tải được danh mục" description={categories.error.message} onRetry={() => void categories.refetch()} /> :
          <div role="group" aria-label="Danh mục" className="seg" style={{ flexWrap: 'nowrap', overflowX: 'auto', alignSelf: 'stretch' }}>{categoryButtons}</div>}
        {showError ? <ErrorState description={error.message} onRetry={() => void products.refetch()} /> : !result ? <Skeleton title="Đang tải thực đơn" /> :
          <>
            {result.items.length ? <ProductGrid products={result.items} onSelect={id => void navigate(`/menu/${id}${search}`)}
              onQuickAdd={product => {
                add({ productId: product.id, variantId: product.variants[0].id, optionIds: [], notes: '', quantity: 1 });
                setAdded(product.name);
              }} /> :
              <EmptyState title="Không tìm thấy món" description="Thử đổi từ khóa hoặc chọn danh mục khác."
                actionLabel="Xem tất cả món" onAction={() => setParams({})} />}
            <Pagination page={result.page} size={result.size} total={result.total} onPageChange={next => update('page', String(next))} />
          </>}
      </div>
      {cart.quantity > 0 && <div className="ft">
        <button type="button" className="btn a" onClick={() => setDrawer(true)}>Xem giỏ · {cart.quantity} món {cart.subtotal !== null && `· ${formatVnd(cart.subtotal)}`}</button>
      </div>}
    </main>
    {added && <div className="fixed inset-x-4 top-4 z-40 mx-auto flex max-w-md justify-center">
      <Toast variant="success" message={`Đã thêm ${added} vào giỏ`} onClose={() => setAdded('')} /></div>}
    <Modal open={filter} title="Lọc theo danh mục" onClose={() => setFilter(false)}><div className="seg">{categoryButtons}</div></Modal>
    <Drawer open={drawer} title="Giỏ hàng" onClose={() => setDrawer(false)}><CartContents /></Drawer>
    <Outlet />
  </>;
}
