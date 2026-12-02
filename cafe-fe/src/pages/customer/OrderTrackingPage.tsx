import { useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate, useParams } from 'react-router';
import { Badge, Button, Card, ErrorState, Skeleton } from '../../components/ui';
import { publicOrderService } from '../../services/publicOrder.service';
import { createStompRealtimeClient, REALTIME_TOPICS } from '../../services/realtime';
import { useCustomerSession } from '../../stores/customerSession';
import type { OrderStatus } from '../../types/customer';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';

const STEPS: { status: OrderStatus; label: string }[] = [
  { status: 'PENDING', label: 'Chờ xác nhận' },
  { status: 'CONFIRMED', label: 'Đã nhận đơn' },
  { status: 'PREPARING', label: 'Đang pha chế' },
  { status: 'READY', label: 'Sẵn sàng' },
  { status: 'COMPLETED', label: 'Hoàn thành' },
];

export function OrderTrackingPage() {
  const { guestToken = '' } = useParams();
  const navigate = useNavigate();
  const session = useCustomerSession((s) => s.session);
  const setLastGuestToken = useCustomerSession((s) => s.setLastGuestToken);

  useEffect(() => {
    if (guestToken) {
      setLastGuestToken(guestToken);
    }
  }, [guestToken, setLastGuestToken]);

  const query = useQuery({
    queryKey: ['public-order-track', guestToken],
    queryFn: ({ signal }) => publicOrderService.trackOrder(guestToken, signal),
    enabled: Boolean(guestToken),
    refetchInterval: (q) => {
      const st = q.state.data?.status;
      if (st === 'COMPLETED' || st === 'CANCELLED') return false;
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return false;
      return 5000;
    },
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

  useEffect(() => {
    if (!session?.accessToken || !guestToken) return;
    const client = createStompRealtimeClient({ getToken: () => session.accessToken });
    const unsub = client.subscribe(REALTIME_TOPICS.USER_ORDERS, () => {
      void query.refetch();
    });
    client.connect();
    return () => {
      unsub();
      void client.disconnect();
    };
  }, [session?.accessToken, guestToken, query]);

  if (query.isPending) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <Skeleton title="Đang tải trạng thái đơn hàng" />
      </main>
    );
  }

  if (query.isError) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <ErrorState
          title="Không tìm thấy đơn hàng"
          description={query.error instanceof Error ? query.error.message : 'Mã theo dõi không hợp lệ.'}
          onRetry={() => void query.refetch()}
        />
      </main>
    );
  }

  const order = query.data;
  const activeStep = STEPS.findIndex((s) => s.status === order.status);

  return (
    <main className="mx-auto grid max-w-lg gap-4 p-4">
      <div className="flex items-center justify-between">
        <h1 className="font-serif text-2xl font-bold">Đơn {order.code}</h1>
        <Badge variant={order.status === 'CANCELLED' ? 'danger' : order.status === 'COMPLETED' ? 'success' : 'info'}>
          {order.status}
        </Badge>
      </div>

      <Card>
        <div className="grid gap-2 text-sm">
          <div className="flex justify-between">
            <span>Hình thức</span>
            <span className="font-semibold">
              {order.channel === 'DINE_IN' ? `Tại bàn ${order.tableCode ?? ''}` : `Mang đi · Số gọi #${order.queueNumber ?? '--'}`}
            </span>
          </div>
          {order.channel === 'TAKEAWAY' && order.ordersAhead > 0 && (
            <p className="text-[var(--color-muted)]">Còn {order.ordersAhead} đơn phía trước.</p>
          )}
          <div className="flex justify-between">
            <span>Thanh toán</span>
            <Badge variant={order.paymentStatus === 'PAID' ? 'success' : 'warning'}>
              {order.paymentStatus === 'PAID' ? 'Đã thanh toán' : order.paymentStatus}
            </Badge>
          </div>
          <div className="flex justify-between text-xs text-[var(--color-muted)]">
            <span>Tạo lúc</span>
            <span>{formatDateTime(order.createdAt)}</span>
          </div>
        </div>
      </Card>

      {order.status !== 'CANCELLED' && (
        <Card>
          <ol className="grid gap-2" aria-label="Tiến độ đơn hàng">
            {STEPS.map((step, idx) => {
              const reached = idx <= activeStep;
              return (
                <li key={step.status} className="flex items-center justify-between text-sm">
                  <span className={reached ? 'font-semibold text-[var(--color-accent)]' : 'text-[var(--color-muted)]'}>
                    {idx + 1}. {step.label}
                  </span>
                  {idx === activeStep && <Badge variant="info">Hiện tại</Badge>}
                </li>
              );
            })}
          </ol>
        </Card>
      )}

      <Card>
        <div className="grid gap-2">
          <h2 className="font-semibold">Chi tiết món</h2>
          {order.items.map((item, idx) => (
            <div key={`${item.productName}-${idx}`} className="flex justify-between text-sm">
              <span>
                {item.quantity} × {item.productName} ({item.variantName}) · <span className="text-xs text-[var(--color-muted)]">{item.kitchenStatus}</span>
              </span>
              <span>{formatVnd(item.lineTotal)}</span>
            </div>
          ))}
          <div className="flex justify-between border-t border-[var(--color-border)] pt-2 font-bold">
            <span>Tổng cộng</span>
            <span>{formatVnd(order.total)}</span>
          </div>
        </div>
      </Card>

      <div className="flex flex-wrap gap-2">
        {order.paymentStatus !== 'PAID' && order.status !== 'CANCELLED' && (
          <Button variant="primary" onClick={() => void navigate(`/pay/${order.guestToken}`)}>
            Thanh toán VNPAY
          </Button>
        )}
        <Link className="inline-flex items-center px-3 py-2 text-sm font-semibold underline" to="/menu">
          Đặt thêm món mới
        </Link>
      </div>
    </main>
  );
}
