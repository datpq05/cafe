import { useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useNavigate, useParams } from 'react-router';
import { Badge, Button, Card, EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { publicOrderService } from '../../services/publicOrder.service';
import type { PaymentProvider } from '../../types/customer';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';

export function PayPage() {
  const { guestToken = '' } = useParams();
  const navigate = useNavigate();
  const keyByProviderRef = useRef<Record<PaymentProvider, string>>({
    VNPAY: createIdempotencyKey(),
    MOMO: createIdempotencyKey(),
  });
  const [chosenProvider, setChosenProvider] = useState<PaymentProvider | null>(null);
  const [paying, setPaying] = useState(false);
  const [payError, setPayError] = useState('');
  const [paymentUrl, setPaymentUrl] = useState('');

  const orderQuery = useQuery({
    queryKey: ['public-order', guestToken],
    queryFn: ({ signal }) => publicOrderService.trackOrder(guestToken, signal),
    enabled: Boolean(guestToken),
  });

  const gatewaysQuery = useQuery({
    queryKey: ['public-payment-gateways'],
    queryFn: ({ signal }) => publicOrderService.listPaymentGateways(signal),
  });

  if (orderQuery.isPending || gatewaysQuery.isPending) {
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

  if (gatewaysQuery.isError) {
    return (
      <main className="mx-auto max-w-md p-4">
        <ErrorState
          title="Không tải được danh sách cổng thanh toán"
          description={gatewaysQuery.error instanceof Error ? gatewaysQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void gatewaysQuery.refetch()}
        />
      </main>
    );
  }

  const order = orderQuery.data;
  const gateways = gatewaysQuery.data;
  const activeGateway =
    (chosenProvider ? gateways.find((g) => g.provider === chosenProvider) : undefined) ?? gateways[0] ?? null;

  const outOfRange =
    activeGateway != null && (order.total < activeGateway.minAmount || order.total > activeGateway.maxAmount);

  function selectGateway(provider: PaymentProvider) {
    setChosenProvider(provider);
    setPayError('');
    setPaymentUrl('');
  }

  async function handleStartGateway() {
    if (!activeGateway || outOfRange) return;
    const provider = activeGateway.provider;
    setPaying(true);
    setPayError('');
    try {
      const key = keyByProviderRef.current[provider];
      const res =
        provider === 'MOMO'
          ? await publicOrderService.createMomo(guestToken, key)
          : await publicOrderService.createVnpay(guestToken, key);
      keyByProviderRef.current[provider] = createIdempotencyKey();
      setPaymentUrl(res.paymentUrl);
      if (typeof window !== 'undefined' && res.paymentUrl && import.meta.env.MODE !== 'test') {
        window.location.assign(res.paymentUrl);
      }
    } catch (err) {
      setPayError(
        err instanceof Error ? err.message : `Không tạo được liên kết thanh toán ${activeGateway.name}.`,
      );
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
          ) : !activeGateway ? (
            <EmptyState
              title="Chưa hỗ trợ thanh toán trực tuyến"
              description="Vui lòng thanh toán trực tiếp tại quầy hoặc quay lại sau."
            />
          ) : (
            <>
              <fieldset className="grid gap-2">
                <legend className="mb-1 text-sm font-semibold">Chọn cổng thanh toán</legend>
                {gateways.map((gw) => {
                  const selected = gw.provider === activeGateway.provider;
                  return (
                    <label
                      key={gw.provider}
                      className={`flex cursor-pointer items-center justify-between rounded-[var(--radius-sm)] border p-3 text-sm ${
                        selected
                          ? 'border-[var(--color-accent)] bg-[var(--color-surface-muted)] font-semibold'
                          : 'border-[var(--color-border)]'
                      }`}
                    >
                      <span className="flex items-center gap-2">
                        <input
                          type="radio"
                          name="paymentGateway"
                          value={gw.provider}
                          checked={selected}
                          onChange={() => selectGateway(gw.provider)}
                        />
                        <span>{gw.name}</span>
                      </span>
                      <span className="text-xs text-[var(--color-muted)]">
                        {gw.provider === 'MOMO' ? 'Ví MoMo / QR' : 'VNPAY QR / Thẻ'}
                      </span>
                    </label>
                  );
                })}
              </fieldset>

              <p className="text-sm text-[var(--color-muted)]">
                {activeGateway.provider === 'MOMO'
                  ? 'Bạn sẽ được chuyển sang MoMo để quét mã QR hoặc xác nhận trên ví MoMo.'
                  : 'Thẻ nội địa, thẻ quốc tế và ví ngân hàng được chọn ở bước tiếp theo trên cổng VNPAY.'}
              </p>

              {outOfRange && (
                <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">
                  Số tiền qua {activeGateway.name} phải từ {formatVnd(activeGateway.minAmount)} đến{' '}
                  {formatVnd(activeGateway.maxAmount)}. Vui lòng chọn cổng khác hoặc trả tại quầy.
                </p>
              )}

              {payError && (
                <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">
                  {payError}
                </p>
              )}

              <Button
                variant="primary"
                disabled={paying || outOfRange}
                onClick={() => void handleStartGateway()}
              >
                {paying ? `Đang chuyển sang ${activeGateway.name}...` : `Thanh toán qua ${activeGateway.name}`}
              </Button>

              {paymentUrl && (
                <a className="text-sm font-semibold underline" href={paymentUrl}>
                  Mở cổng thanh toán {activeGateway.name}
                </a>
              )}
            </>
          )}
        </div>
      </Card>
    </main>
  );
}
