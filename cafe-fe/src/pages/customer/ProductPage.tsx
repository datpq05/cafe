import { useLocation, useNavigate, useParams } from 'react-router';
import { EmptyState, ErrorState, Modal, Skeleton } from '../../components/ui';
import { isNotFound, isShownError } from '../../features/menu/errors';
import { ProductDetailModal } from '../../features/menu/ProductDetailModal';
import { useProduct } from '../../features/menu/queries';
import { useCart } from '../../stores/cart';

function Unavailable() {
  return <EmptyState title="Không tìm thấy món" description="Món này không còn trong thực đơn." />;
}
export function ProductPage() {
  const id = Number(useParams().id);
  const { search } = useLocation();
  const navigate = useNavigate();
  const close = () => void navigate(`/menu${search}`, { replace: true });
  if (!Number.isSafeInteger(id) || id < 1) {
    return <Modal open title="Chi tiết món" onClose={close}><Unavailable /></Modal>;
  }
  return <Detail id={id} onClose={close} />;
}
function Detail({ id, onClose }: { id: number; onClose: () => void }) {
  const { pathname, search } = useLocation();
  const navigate = useNavigate();
  const query = useProduct(id);
  const add = useCart(state => state.add);
  if (query.data && !query.isError) {
    return (
      <ProductDetailModal
        product={query.data}
        onClose={onClose}
        onAdd={line => { add(line); onClose(); }}
        onRequireLogin={() => void navigate(`/login?redirect=${encodeURIComponent(pathname + search)}`)}
      />
    );
  }
  const missing = isNotFound(query.error);
  return <Modal open title="Chi tiết món" onClose={onClose}>
    {missing ? <Unavailable /> : isShownError(query.error) ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} />
      : <Skeleton title="Đang tải chi tiết món" />}
  </Modal>;
}
