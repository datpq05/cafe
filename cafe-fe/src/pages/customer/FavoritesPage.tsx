import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';

export function FavoritesPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const session = useCustomerSession((s) => s.session);

  const favQuery = useQuery({
    queryKey: ['customer-favorites', session?.customer.id],
    queryFn: ({ signal }) => customerService.favorites(signal),
    enabled: Boolean(session),
  });

  if (!session) {
    return (
      <main className="ph"><div className="scr">
        <EmptyState
          title="Đăng nhập để xem món yêu thích"
          description="Lưu lại những món bạn thích để đặt nhanh hơn."
          actionLabel="Đăng nhập"
          onAction={() => void navigate('/login?redirect=/favorites')}
        />
      </div></main>
    );
  }

  if (favQuery.isPending) {
    return (
      <main className="ph"><div className="scr">
        <Skeleton title="Đang tải danh sách yêu thích" />
      </div></main>
    );
  }

  if (favQuery.isError) {
    return (
      <main className="ph"><div className="scr">
        <ErrorState
          title="Không tải được món yêu thích"
          description={favQuery.error instanceof Error ? favQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void favQuery.refetch()}
        />
      </div></main>
    );
  }

  async function handleRemove(productId: number) {
    await customerService.removeFavorite(productId);
    await qc.invalidateQueries({ queryKey: ['customer-favorites'] });
  }

  return (
    <main className="ph">
      <div className="scr">
        <div className="row">
          <Link className="back" to="/profile" aria-label="Quay lại">←</Link>
          <h1>Món yêu thích</h1>
        </div>
        {!favQuery.data.length ? (
          <EmptyState
            title="Chưa có món yêu thích"
            description="Hãy đánh dấu trái tim ở món bạn thích trong thực đơn."
            actionLabel="Khám phá thực đơn"
            onAction={() => void navigate('/menu')}
          />
        ) : (
          favQuery.data.map((item) => (
            <article key={item.productId} className="card row" style={{ padding: 12 }}>
              {item.imageUrl && (
                <img
                  src={item.imageUrl}
                  alt=""
                  style={{ width: 84, height: 84, objectFit: 'cover', borderRadius: 14 }}
                />
              )}
              <div className="grow col g6">
                <Link className="b7" to={`/menu/${item.productId}`}>{item.name}</Link>
                <div className="sb">
                  <span className={`b ${item.status === 'ACTIVE' ? 'g' : 'y'}`}>{productStatusLabel(item.status)}</span>
                  <button type="button" className="btn s" onClick={() => void handleRemove(item.productId)}>
                    Bỏ thích
                  </button>
                </div>
              </div>
            </article>
          ))
        )}
      </div>
    </main>
  );
}
import { productStatusLabel } from '../../utils/labels';
