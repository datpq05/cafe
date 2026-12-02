import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { Badge, Button, Card, EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';

export function FavoritesPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const session = useCustomerSession((s) => s.session);

  const favQuery = useQuery({
    queryKey: ['customer-favorites'],
    queryFn: ({ signal }) => customerService.favorites(signal),
    enabled: Boolean(session),
  });

  if (!session) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <EmptyState
          title="Đăng nhập để xem món yêu thích"
          description="Lưu lại những món bạn thích để đặt nhanh hơn."
          actionLabel="Đăng nhập"
          onAction={() => void navigate('/login?redirect=/favorites')}
        />
      </main>
    );
  }

  if (favQuery.isPending) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <Skeleton title="Đang tải danh sách yêu thích" />
      </main>
    );
  }

  if (favQuery.isError) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <ErrorState
          title="Không tải được món yêu thích"
          description={favQuery.error instanceof Error ? favQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void favQuery.refetch()}
        />
      </main>
    );
  }

  async function handleRemove(productId: number) {
    await customerService.removeFavorite(productId);
    await qc.invalidateQueries({ queryKey: ['customer-favorites'] });
  }

  return (
    <main className="mx-auto grid max-w-lg gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Món yêu thích</h1>
      {!favQuery.data.length ? (
        <EmptyState
          title="Chưa có món yêu thích"
          description="Hãy đánh dấu trái tim ở món bạn thích trong thực đơn."
          actionLabel="Khám phá thực đơn"
          onAction={() => void navigate('/menu')}
        />
      ) : (
        <div className="grid gap-3">
          {favQuery.data.map((item) => (
            <Card key={item.productId}>
              <div className="flex items-center justify-between gap-2">
                <div>
                  <Link className="font-semibold underline" to={`/menu/${item.productId}`}>
                    {item.name}
                  </Link>
                  <div className="mt-1">
                    <Badge variant={item.status === 'ACTIVE' ? 'success' : 'warning'}>{item.status}</Badge>
                  </div>
                </div>
                <Button size="sm" variant="ghost" onClick={() => void handleRemove(item.productId)}>
                  Bỏ thích
                </Button>
              </div>
            </Card>
          ))}
        </div>
      )}
    </main>
  );
}
