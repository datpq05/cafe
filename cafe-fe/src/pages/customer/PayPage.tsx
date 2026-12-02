import { useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useNavigate, useParams } from 'react-router';
import { Badge, Button, Card, ErrorState, Skeleton } from '../../components/ui';
import { publicOrderService } from '../../services/publicOrder.service';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';

export function PayPage() {
  const { guestToken = '' } = useParams();
  const navigate = useNavigate();
  const keyRef = useRef<string>(createIdempotencyKey());
  const [paying, setPaying] = useState(false);
  const [payError, setPayError] = useState('');
  const [paymentUrl, setPaymentUrl] = useState('');

  const orderQuery = useQuery({
    queryKey: ['public-order', guestToken],
    queryFn: ({ signal }) => publicOrderService.trackOrder(guestToken, signal),
    enabled: Boolean(guestToken),
  });

  if (orderQuery.isPending) {
    return (
      <main className="mx-auto max-w-md p-4">
        <Skeleton title="Đang tải thông tin thanh toán" />
      </main>
    );
  }

  if (orderQuery.isError) {
    return (
      <main className="mx-auto max-w-md p-4">
        <ErrorState
          title="Không tải được đơn hàng"
          description={orderQuery.error instanceof Error ? orderQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void orderQuery.refetch()}
        />
      </main>
    );
  }

  const order = orderQuery.data;

  async function handleStartVnpay() {
    setPaying(true);
    setPayError('');
    try {
      const res = await publicOrderService.createVnpay(guestToken, keyRef.current);
      setPaymentUrl(res.paymentUrl);
      if (typeof window !== 'undefined' && res.paymentUrl && import.meta.env.MODE !== 'test') {
        window.location.assign(res.paymentUrl);
      }
    } catch (err) {
      setPayError(err instanceof Error ? err.message : 'Không tạo được liên kết thanh toán VNPAY.');
    } finally {
      setPaying(false);
    }
  }

  return (
    <main className="mx-auto grid max-w-md gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Thanh toán đơn {order.code}</h1>
      <Card>
        <div className="grid gap-3">
          <div className="flex items-center justify-between">
            <span>Trạng thái thanh toán</span>
            <Badge variant={order.paymentStatus === 'PAID' ? 'success' : 'warning'}>{order.paymentStatus}</Badge>
          </div>
          <div className="flex items-center justify-between text-lg font-bold">
            <span>Số tiền cần trả</span>
            <span>{formatVnd(order.total)}</span>
          </div>
          {order.paymentStatus === 'PAID' ? (
            <Button variant="primary" onClick={() => void navigate(`/orders/${guestToken}`)}>
              Theo dõi đơn hàng
            </Button>
          ) : (
            <>
              <p className="text-sm text-[var(--color-muted)]">
                Thẻ nội địa, thẻ quốc tế và ví ngân hàng được chọn ở bước tiếp theo trên cổng VNPAY.
              </p>
              {payError && (
                <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">
                  {payError}
                </p>
              )}
              <Button variant="primary" disabled={paying} onClick={() => void handleStartVnpay()}>
                {paying ? 'Đang chuyển sang VNPAY...' : 'Thanh toán qua VNPAY'}
              </Button>
              {paymentUrl && (
                <a className="text-sm font-semibold underline" href={paymentUrl}>
                  Mở cổng thanh toán VNPAY
                </a>
              )}
            </>
          )}
        </div>
      </Card>
    </main>
  );
}
