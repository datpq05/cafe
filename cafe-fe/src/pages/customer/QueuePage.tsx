import { useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Card, EmptyState, ErrorState, Skeleton } from '../../components/ui';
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
      <main className="mx-auto max-w-3xl p-4">
        <Skeleton title="Đang tải bảng gọi số" />
      </main>
    );
  }

  if (query.isError) {
    return (
      <main className="mx-auto max-w-3xl p-4">
        <ErrorState
          title="Không tải được hàng chờ"
          description={query.error instanceof Error ? query.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void query.refetch()}
        />
      </main>
    );
  }

  const { serving, preparing } = query.data;
  const empty = !serving.length && !preparing.length;

  return (
    <main className="mx-auto grid max-w-3xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Bảng gọi số mang đi</h1>
      {empty ? (
        <EmptyState title="Chưa có đơn mang đi đang chờ" description="Các số gọi mới sẽ tự động hiển thị tại đây." />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2">
          <Card>
            <h2 className="mb-3 font-serif text-lg font-bold text-[var(--color-accent)]">Mời nhận món</h2>
            {serving.length ? (
              <div className="flex flex-wrap gap-2">
                {serving.map((num) => (
                  <span key={num} className="rounded-[var(--radius-md)] bg-[var(--color-accent)] px-4 py-2 text-2xl font-bold text-white">
                    #{num}
                  </span>
                ))}
              </div>
            ) : (
              <p className="text-sm text-[var(--color-muted)]">Chưa có số đang mời.</p>
            )}
          </Card>
          <Card>
            <h2 className="mb-3 font-serif text-lg font-bold">Đang pha chế</h2>
            {preparing.length ? (
              <div className="flex flex-wrap gap-2">
                {preparing.map((num) => (
                  <span key={num} className="rounded-[var(--radius-md)] border border-[var(--color-border)] px-4 py-2 text-xl font-semibold">
                    #{num}
                  </span>
                ))}
              </div>
            ) : (
              <p className="text-sm text-[var(--color-muted)]">Không có đơn đang pha.</p>
            )}
          </Card>
        </div>
      )}
    </main>
  );
}
