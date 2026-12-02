import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { Badge, Button, Card, ErrorState, Skeleton } from '../../components/ui';
import { publicOrderService } from '../../services/publicOrder.service';
import { useCustomerSession } from '../../stores/customerSession';
import type { PublicOrderResponse } from '../../types/customer';
import { formatVnd } from '../../utils/money';

const MAX_WAIT_MS = 60_000;
const POLL_MS = 3_000;

export function PayReturnPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const lastGuestToken = useCustomerSession((s) => s.lastGuestToken);
  const guestToken = params.get('guestToken') ?? lastGuestToken ?? '';
  const providerName = params.get('provider')?.toUpperCase() === 'MOMO' ? 'MoMo' : 'VNPAY';
  const [order, setOrder] = useState<PublicOrderResponse | null>(null);
  const [error, setError] = useState('');
  const [timedOut, setTimedOut] = useState(false);
  const [attempt, setAttempt] = useState(0);

  function retryPoll() {
    setTimedOut(false);
    setError('');
    setAttempt((a) => a + 1);
  }

  useEffect(() => {
    if (!guestToken) return;
    let cancelled = false;
    const deadline = Date.now() + MAX_WAIT_MS;

    async function poll() {
      try {
        const latest = await publicOrderService.trackOrder(guestToken);
        if (cancelled) return;
        setError('');
        setOrder(latest);
        if (latest.paymentStatus === 'PAID' || latest.paymentStatus === 'FAILED' || latest.paymentStatus === 'REFUNDED') {
          return;
        }
        if (Date.now() >= deadline) {
          setTimedOut(true);
          return;
        }
        window.setTimeout(() => {
          if (!cancelled) void poll();
        }, POLL_MS);
      } catch (err) {
        if (cancelled) return;
        setError(err instanceof Error ? err.message : 'Không kiểm tra được trạng thái thanh toán.');
      }
    }

    void poll();
    return () => {
      cancelled = true;
    };
  }, [guestToken, attempt]);

  if (!guestToken) {
    return (
      <main className="mx-auto max-w-md p-4">
        <ErrorState
          title="Không tìm thấy mã theo dõi đơn"
          description="Vui lòng mở lại đơn hàng từ lịch sử hoặc đặt lại đơn mới."
          retryLabel="Về thực đơn"
          onRetry={() => void navigate('/menu')}
        />
      </main>
    );
  }

  return (
    <main className="mx-auto grid max-w-md gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Kết quả thanh toán ({providerName})</h1>
      {!order && !error ? (
        <Skeleton title={`Đang chờ máy chủ xác nhận giao dịch ${providerName}`} />
      ) : error ? (
        <ErrorState title="Chưa xác nhận được thanh toán" description={error} onRetry={retryPoll} />
      ) : order ? (
        <Card>
          <div className="grid gap-3">
            <div className="flex items-center justify-between">
              <span className="font-semibold">Đơn {order.code}</span>
              <Badge variant={order.paymentStatus === 'PAID' ? 'success' : order.paymentStatus === 'FAILED' ? 'danger' : 'warning'}>
                {order.paymentStatus === 'PAID'
                  ? 'Đã thanh toán'
                  : order.paymentStatus === 'FAILED'
                    ? 'Thanh toán thất bại'
                    : 'Đang chờ máy chủ xác nhận'}
              </Badge>
            </div>
            <p className="text-sm">Tổng đơn: {formatVnd(order.total)}</p>
            <p className="text-xs text-[var(--color-muted)]">Cổng thanh toán: {providerName}</p>
            {order.paymentStatus === 'PAID' ? (
              <Button variant="primary" onClick={() => void navigate(`/orders/${guestToken}`)}>
                Theo dõi pha chế
              </Button>
            ) : (
              <>
                <p role="status" className="text-sm text-[var(--color-muted)]">
                  {timedOut
                    ? `Đã hết 60 giây chờ xác nhận tự động từ ${providerName}. Bạn có thể kiểm tra lại hoặc thanh toán lại.`
                    : order.paymentStatus === 'FAILED'
                      ? `Giao dịch ${providerName} chưa thành công. Bạn có thể thử thanh toán lại hoặc đổi cổng khác.`
                      : `Hệ thống đang chờ xác nhận chính thức từ ${providerName} (tối đa 60 giây).`}
                </p>
                <div className="flex flex-wrap gap-2">
                  <Button variant="primary" onClick={retryPoll}>
                    Kiểm tra lại trạng thái
                  </Button>
                  <Button onClick={() => void navigate(`/pay/${guestToken}`)}>Thử thanh toán lại</Button>
                </div>
              </>
            )}
          </div>
        </Card>
      ) : null}
    </main>
  );
}
