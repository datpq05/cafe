import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';
import { formatDateTime } from '../../utils/datetime';

export function NotificationsPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const session = useCustomerSession((s) => s.session);

  const notifQuery = useQuery({
    queryKey: ['customer-notifications', session?.customer.id],
    queryFn: ({ signal }) => customerService.notifications(signal),
    enabled: Boolean(session),
  });
  const markRead = useMutation({
    mutationFn: () => customerService.markNotificationsRead(),
    onSuccess: async () => {
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['customer-notifications'] }),
        qc.invalidateQueries({ queryKey: ['customer-me'] }),
      ]);
    },
  });

  if (!session) {
    return (
      <main className="ph"><div className="scr">
        <EmptyState
          title="Đăng nhập để xem thông báo"
          description="Nhận thông báo trạng thái đơn và phiếu quà sắp hết hạn."
          actionLabel="Đăng nhập"
          onAction={() => void navigate('/login?redirect=/notifications')}
        />
      </div></main>
    );
  }

  if (notifQuery.isPending) {
    return (
      <main className="ph"><div className="scr">
        <Skeleton title="Đang tải thông báo" />
      </div></main>
    );
  }

  if (notifQuery.isError) {
    return (
      <main className="ph"><div className="scr">
        <ErrorState
          title="Không tải được thông báo"
          description={notifQuery.error instanceof Error ? notifQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void notifQuery.refetch()}
        />
      </div></main>
    );
  }

  return (
    <main className="ph">
      <div className="scr">
        <div className="sb">
          <h1>Thông báo</h1>
          {notifQuery.data.some((n) => !n.readAt) && (
            <button type="button" className="btn s" disabled={markRead.isPending} onClick={() => markRead.mutate()}>
              Đánh dấu đã đọc tất cả
            </button>
          )}
        </div>
        {markRead.isError && <p role="alert">{markRead.error.message}</p>}

        {!notifQuery.data.length ? (
          <EmptyState title="Chưa có thông báo nào" description="Các cập nhật mới về đơn và ưu đãi sẽ hiển thị tại đây." />
        ) : (
          notifQuery.data.map((n) => (
            <article key={n.id} className="card col g4">
              <div className="sb">
                <b>{n.title}</b>
                <span className={`b ${n.readAt ? '' : 'y'}`}>{n.readAt ? 'Đã đọc' : 'Mới'}</span>
              </div>
              <p>{n.body}</p>
              <div className="sb mut sm">
                <span>{formatDateTime(n.createdAt)}</span>
                {n.link && <Link className="b7 acc" to={n.link}>Xem chi tiết</Link>}
              </div>
            </article>
          ))
        )}
      </div>
    </main>
  );
}
