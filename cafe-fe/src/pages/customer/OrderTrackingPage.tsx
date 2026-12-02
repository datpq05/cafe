import { useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate, useParams } from 'react-router';
import { ErrorState, Skeleton } from '../../components/ui';
import { publicOrderService } from '../../services/publicOrder.service';
import { createStompRealtimeClient, REALTIME_TOPICS } from '../../services/realtime';
import { useCustomerSession } from '../../stores/customerSession';
import type { OrderStatus } from '../../types/customer';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';
import { kitchenStatusLabel, orderStatusLabel, paymentStatusLabel } from '../../utils/labels';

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
    queryKey: ['public-order-track', session?.customer.id ?? null, guestToken],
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
      <main className="ph"><div className="scr">
        <Skeleton title="Đang tải trạng thái đơn hàng" />
      </div></main>
    );
  }

  if (query.isError) {
    return (
      <main className="ph"><div className="scr">
        <ErrorState
          title="Không tìm thấy đơn hàng"
          description={query.error instanceof Error ? query.error.message : 'Mã theo dõi không hợp lệ.'}
          onRetry={() => void query.refetch()}
        />
      </div></main>
    );
  }

  const order = query.data;
  const activeStep = STEPS.findIndex((s) => s.status === order.status);

  const cancelled = order.status === 'CANCELLED';
  return (
    <main className="ph">
      <div className="scr">
        <div className="row">
          <Link className="back" to="/orders" aria-label="Quay lại">←</Link>
          <h1 className="grow">Đơn {order.code}</h1>
          <span className={`b ${cancelled ? 'r' : order.status === 'COMPLETED' ? 'g' : 'u'}`}>{orderStatusLabel(order.status)}</span>
        </div>

        {order.channel === 'TAKEAWAY' ? (
          <section
            className="col g6"
            style={{ background: 'var(--color-dark)', color: 'var(--color-text-on-dark)', borderRadius: 22, padding: 22 }}
          >
            <span className="sm">Số gọi của bạn</span>
            <b className="num" style={{ fontSize: 52, lineHeight: 1.1 }}>{order.queueNumber ?? '--'}</b>
            {order.ordersAhead > 0 && <span>Còn {order.ordersAhead} đơn phía trước.</span>}
            {order.estimatedWaitMinutes != null && <span>Thời gian chờ ước tính: {order.estimatedWaitMinutes} phút</span>}
          </section>
        ) : null}

        <section className="card col g6">
          <div className="sb">
            <span>Hình thức</span>
            <b>{order.channel === 'DINE_IN' ? `Tại bàn ${order.tableCode ?? ''}` : `Mang đi · Số gọi #${order.queueNumber ?? '--'}`}</b>
          </div>
          <div className="sb">
            <span>Thanh toán</span>
            <span className={`b ${order.paymentStatus === 'PAID' ? 'g' : 'y'}`}>
              {paymentStatusLabel(order.paymentStatus)}
            </span>
          </div>
          {order.pickupAt && <div>Giờ lấy món: {formatDateTime(order.pickupAt)}</div>}
          {order.cupName && <div>Tên trên ly: {order.cupName}</div>}
          {order.estimatedPoints != null && order.estimatedPoints > 0 && <div>Nhận {order.estimatedPoints} điểm khi hoàn thành và thanh toán</div>}
          <div className="sb mut sm">
            <span>Tạo lúc</span>
            <span>{formatDateTime(order.createdAt)}</span>
          </div>
        </section>

        {!cancelled && (
          <ol className="card col" aria-label="Tiến độ đơn hàng" style={{ listStyle: 'none', margin: 0 }}>
            {STEPS.map((step, idx) => {
              const reached = idx <= activeStep;
              return (
                <li key={step.status} className="sb" style={{ minHeight: 40 }}>
                  <span className="row">
                    <span
                      className="av"
                      aria-hidden="true"
                      style={{
                        width: 28,
                        height: 28,
                        background: reached ? 'var(--color-accent)' : 'var(--color-pill)',
                        color: reached ? 'var(--color-accent-contrast)' : 'var(--color-text-muted)',
                      }}
                    >
                      {idx < activeStep ? '✓' : idx + 1}
                    </span>
                    <b className={reached ? 'acc' : 'mut'}>{step.label}</b>
                  </span>
                  {idx === activeStep && <span className="b u">Hiện tại</span>}
                  {order.timeline?.find((entry) => entry.status === step.status)?.changedAt && <time>{formatDateTime(order.timeline.find((entry) => entry.status === step.status)!.changedAt)}</time>}
                </li>
              );
            })}
          </ol>
        )}
        {cancelled && order.timeline && <ol className="card col" aria-label="Lịch sử trạng thái đơn hàng">{order.timeline.map((entry, index) => <li key={`${entry.status}-${index}`}>{orderStatusLabel(entry.status)} · {formatDateTime(entry.changedAt)}</li>)}</ol>}

        <section className="card col g6">
          <h2>Chi tiết món</h2>
          {order.items.map((item, idx) => (
            <div key={`${item.productName}-${idx}`} className="sb">
              <span>
                {item.quantity} × {item.productName} ({item.variantName}) · <span className="mut sm">{kitchenStatusLabel(item.kitchenStatus)}</span>
              </span>
              <span className="num">{formatVnd(item.lineTotal)}</span>
            </div>
          ))}
          <hr className="hr" />
          <div className="sb b7">
            <span>Tổng cộng</span>
            <span className="num">{formatVnd(order.total)}</span>
          </div>
        </section>

        <Link className="btn" to="/menu">Đặt thêm món mới</Link>
      </div>
      {order.paymentStatus !== 'PAID' && !cancelled && (
        <div className="ft">
          <button type="button" className="btn a full" onClick={() => void navigate(`/pay/${order.guestToken}`)}>
            Thanh toán MoMo / VNPAY
          </button>
        </div>
      )}
    </main>
  );
}
