import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { ErrorState, Skeleton } from '../../components/ui';
import { publicOrderService } from '../../services/publicOrder.service';
import { useCustomerSession } from '../../stores/customerSession';
import type { PublicOrderResponse } from '../../types/customer';
import { formatVnd } from '../../utils/money';
import { findPosPayment } from '../../utils/posPaymentReturn';

const MAX_WAIT_MS = 60_000;
const POLL_MS = 3_000;

export function PayReturnPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const lastGuestToken = useCustomerSession((s) => s.lastGuestToken);
  const guestToken = params.get('guestToken') ?? lastGuestToken ?? '';
  const txnRef = params.get('txnRef') ?? '';
  const posOrderId = params.get('provider')?.toUpperCase() === 'MOMO' && txnRef
    ? findPosPayment(txnRef) : null;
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
    if (posOrderId !== null) {
      void navigate(`/pos/pay/${posOrderId}`, { replace: true });
    }
  }, [navigate, posOrderId]);

  useEffect(() => {
    if (!guestToken || posOrderId !== null) return;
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
  }, [guestToken, attempt, posOrderId]);

  if (posOrderId !== null) {
    return <main className="ph"><Skeleton title="Đang mở màn hình thanh toán POS" /></main>;
  }

  if (!guestToken) {
    return (
      <main className="ph"><div className="scr">
        <ErrorState
          title="Không tìm thấy mã theo dõi đơn"
          description="Vui lòng mở lại đơn hàng từ lịch sử hoặc đặt lại đơn mới."
          retryLabel="Về thực đơn"
          onRetry={() => void navigate('/menu')}
        />
      </div></main>
    );
  }

  const statusClass = order?.paymentStatus === 'PAID' ? 'g' : order?.paymentStatus === 'FAILED' ? 'r' : 'y';
  return (
    <main className="ph">
      <div className="scr">
        <h1>Kết quả thanh toán ({providerName})</h1>
        {!order && !error ? (
          <Skeleton title={`Đang chờ máy chủ xác nhận giao dịch ${providerName}`} />
        ) : error ? (
          <ErrorState title="Chưa xác nhận được thanh toán" description={error} onRetry={retryPoll} />
        ) : order ? (
          <section className="card col">
            <div className="sb">
              <b>Đơn {order.code}</b>
              <span className={`b ${statusClass}`}>
                {order.paymentStatus === 'PAID'
                  ? 'Đã thanh toán'
                  : order.paymentStatus === 'FAILED'
                    ? 'Thanh toán thất bại'
                    : 'Đang chờ máy chủ xác nhận'}
              </span>
            </div>
            <div className="sb">
              <span>Tổng đơn</span>
              <b className="num">{formatVnd(order.total)}</b>
            </div>
            <span className="mut sm">Cổng thanh toán: {providerName}</span>
            {order.paymentStatus === 'PAID' ? (
              <button type="button" className="btn p" onClick={() => void navigate(`/orders/${guestToken}`)}>
                Theo dõi pha chế
              </button>
            ) : (
              <>
                <p role="status" className="note">
                  {timedOut
                    ? `Đã hết 60 giây chờ xác nhận tự động từ ${providerName}. Bạn có thể kiểm tra lại hoặc thanh toán lại.`
                    : order.paymentStatus === 'FAILED'
                      ? `Giao dịch ${providerName} chưa thành công. Bạn có thể thử thanh toán lại hoặc đổi cổng khác.`
                      : `Hệ thống đang chờ xác nhận chính thức từ ${providerName} (tối đa 60 giây).`}
                </p>
                <div className="row">
                  <button type="button" className="btn p" onClick={retryPoll}>Kiểm tra lại trạng thái</button>
                  <button type="button" className="btn" onClick={() => void navigate(`/pay/${guestToken}`)}>Thử thanh toán lại</button>
                </div>
              </>
            )}
          </section>
        ) : null}
      </div>
    </main>
  );
}
