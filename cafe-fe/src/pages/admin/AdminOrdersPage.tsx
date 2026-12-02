import { useQuery } from '@tanstack/react-query';
import { useSearchParams } from 'react-router';
import { Badge, Card, EmptyState, ErrorState, Pagination, Skeleton, Tabs } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';

export function AdminOrdersPage() {
  const [params, setParams] = useSearchParams();
  const status = params.get('status') ?? '';
  const page = Math.max(0, Number(params.get('page')) || 0);

  const query = useQuery({
    queryKey: ['admin-orders', status, page],
    queryFn: ({ signal }) => adminService.listOrders({ status: status || undefined, page, size: 20 }, signal),
  });

  function updateFilter(key: string, val: string) {
    const next = new URLSearchParams(params);
    if (key !== 'page') next.delete('page');
    if (val) next.set(key, val);
    else next.delete(key);
    setParams(next);
  }

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Đơn hàng</h1>
      <Tabs
        activeId={status}
        onChange={(v) => updateFilter('status', v)}
        items={[
          { id: '', label: 'Tất cả' },
          { id: 'PENDING', label: 'Chờ' },
          { id: 'PREPARING', label: 'Đang pha' },
          { id: 'COMPLETED', label: 'Hoàn thành' },
          { id: 'CANCELLED', label: 'Đã hủy' },
        ]}
      />

      {query.isPending ? (
        <Skeleton title="Đang tải đơn hàng" />
      ) : query.isError ? (
        <ErrorState description={query.error.message} onRetry={() => void query.refetch()} />
      ) : !query.data.items.length ? (
        <EmptyState title="Không có đơn nào" description="Thử đổi bộ lọc trạng thái." />
      ) : (
        <>
          <div className="grid gap-2">
            {query.data.items.map((o) => (
              <Card key={o.id}>
                <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
                  <div>
                    <span className="font-bold">{o.code}</span> · {o.channel} · {o.cashierName ?? o.source}
                    <p className="text-xs text-[var(--color-muted)]">{formatDateTime(o.createdAt)}</p>
                  </div>
                  <div className="flex items-center gap-2">
                    <Badge variant={o.status === 'COMPLETED' ? 'success' : 'info'}>{o.status}</Badge>
                    <span className="font-bold">{formatVnd(o.netRevenue)}</span>
                  </div>
                </div>
              </Card>
            ))}
          </div>
          <Pagination
            page={query.data.page}
            size={query.data.size}
            total={query.data.total}
            onPageChange={(next) => updateFilter('page', String(next))}
          />
        </>
      )}
    </main>
  );
}
