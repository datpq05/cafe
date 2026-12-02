import { useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { publicOrderService } from '../../services/publicOrder.service';

export function QueuePage() {
  const query = useQuery({
    queryKey: ['public-queue'],
    queryFn: ({ signal }) => publicOrderService.queue(signal),
    refetchInterval: () => (typeof document !== 'undefined' && document.visibilityState === 'hidden' ? false : 5000),
  });

  useEffect(() => {
    const onVis = () => {
      if (document.visibilityState === 'visible') {
        void query.refetch();
      }
    };
    document.addEventListener('visibilitychange', onVis);
    return () => document.removeEventListener('visibilitychange', onVis);
  }, [query]);

  if (query.isPending) {
    return (
      <main className="ph"><div className="scr">
        <Skeleton title="Đang tải bảng gọi số" />
      </div></main>
    );
  }

  if (query.isError) {
    return (
      <main className="ph"><div className="scr">
        <ErrorState
          title="Không tải được hàng chờ"
          description={query.error instanceof Error ? query.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void query.refetch()}
        />
      </div></main>
    );
  }

  const { serving, preparing } = query.data;
  const empty = !serving.length && !preparing.length;

  return (
    <main className="ph">
      <div className="scr">
        <h1>Bảng gọi số mang đi</h1>
        {empty ? (
          <EmptyState title="Chưa có đơn mang đi đang chờ" description="Các số gọi mới sẽ tự động hiển thị tại đây." />
        ) : (
          <>
            <section className="card col">
              <h2 className="acc serif">Mời nhận món</h2>
              {serving.length ? (
                <div className="row">
                  {serving.map((num) => (
                    <span key={num} className="b k num" style={{ fontSize: 24, padding: '8px 18px' }}>#{num}</span>
                  ))}
                </div>
              ) : (
                <p className="mut sm">Chưa có số đang mời.</p>
              )}
            </section>
            <section className="card col">
              <h2 className="serif">Đang pha chế</h2>
              {preparing.length ? (
                <div className="row">
                  {preparing.map((num) => (
                    <span key={num} className="b num" style={{ fontSize: 20, padding: '6px 16px', border: '1px solid var(--color-border)' }}>#{num}</span>
                  ))}
                </div>
              ) : (
                <p className="mut sm">Không có đơn đang pha.</p>
              )}
            </section>
          </>
        )}
      </div>
    </main>
  );
}
