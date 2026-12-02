import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { Badge, Button, Card, EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';
import { formatDateTime } from '../../utils/datetime';

export function NotificationsPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const session = useCustomerSession((s) => s.session);

  const notifQuery = useQuery({
    queryKey: ['customer-notifications'],
    queryFn: ({ signal }) => customerService.notifications(signal),
    enabled: Boolean(session),
  });

  if (!session) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <EmptyState
          title="Đăng nhập để xem thông báo"
          description="Nhận thông báo trạng thái đơn và phiếu quà sắp hết hạn."
          actionLabel="Đăng nhập"
          onAction={() => void navigate('/login?redirect=/notifications')}
        />
      </main>
    );
  }

  if (notifQuery.isPending) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <Skeleton title="Đang tải thông báo" />
      </main>
    );
  }

  if (notifQuery.isError) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <ErrorState
          title="Không tải được thông báo"
          description={notifQuery.error instanceof Error ? notifQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void notifQuery.refetch()}
        />
      </main>
    );
  }

  async function markAllRead() {
    await customerService.markNotificationsRead();
    await qc.invalidateQueries({ queryKey: ['customer-notifications'] });
  }

  return (
    <main className="mx-auto grid max-w-lg gap-4 p-4">
      <div className="flex items-center justify-between">
        <h1 className="font-serif text-2xl font-bold">Thông báo</h1>
        {notifQuery.data.some((n) => !n.readAt) && (
          <Button size="sm" variant="secondary" onClick={() => void markAllRead()}>
            Đánh dấu đã đọc tất cả
          </Button>
        )}
      </div>

      {!notifQuery.data.length ? (
        <EmptyState title="Chưa có thông báo nào" description="Các cập nhật mới về đơn và ưu đãi sẽ hiển thị tại đây." />
      ) : (
        <div className="grid gap-3">
          {notifQuery.data.map((n) => (
            <Card key={n.id}>
              <div className="grid gap-1 text-sm">
                <div className="flex items-center justify-between">
                  <span className="font-semibold">{n.title}</span>
                  <Badge variant={n.readAt ? 'neutral' : 'info'}>{n.readAt ? 'Đã đọc' : 'Mới'}</Badge>
                </div>
                <p>{n.body}</p>
                <div className="flex items-center justify-between text-xs text-[var(--color-muted)]">
                  <span>{formatDateTime(n.createdAt)}</span>
                  {n.link && <Link className="font-semibold underline" to={n.link}>Xem chi tiết</Link>}
                </div>
              </div>
            </Card>
          ))}
        </div>
      )}
    </main>
  );
}
