import { useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate, useParams } from 'react-router';
import { EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { publicOrderService } from '../../services/publicOrder.service';
import type { PaymentProvider } from '../../types/customer';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';
import { paymentStatusLabel } from '../../utils/labels';
import { useCustomerSession } from '../../stores/customerSession';

export function PayPage() {
  const customerId = useCustomerSession(s => s.session?.customer.id);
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
    queryKey: ['public-order', customerId ?? null, guestToken],
    queryFn: ({ signal }) => publicOrderService.trackOrder(guestToken, signal),
    enabled: Boolean(guestToken),
  });

  const gatewaysQuery = useQuery({
    queryKey: ['public-payment-gateways'],
    queryFn: ({ signal }) => publicOrderService.listPaymentGateways(signal),
  });

  if (orderQuery.isPending || gatewaysQuery.isPending) {
    return (
      <main className="ph"><div className="scr">
        <Skeleton title="Đang tải thông tin thanh toán" />
      </div></main>
    );
  }

  if (orderQuery.isError) {
    return (
      <main className="ph"><div className="scr">
        <ErrorState
          title="Không tải được đơn hàng"
          description={orderQuery.error instanceof Error ? orderQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void orderQuery.refetch()}
        />
      </div></main>
    );
  }

  if (gatewaysQuery.isError) {
    return (
      <main className="ph"><div className="scr">
        <ErrorState
          title="Không tải được danh sách cổng thanh toán"
          description={gatewaysQuery.error instanceof Error ? gatewaysQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void gatewaysQuery.refetch()}
        />
      </div></main>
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

  const paid = order.paymentStatus === 'PAID';
  return (
    <main className="ph">
      <div className="scr">
        <div className="row">
          <Link className="back" to={`/orders/${guestToken}`} aria-label="Quay lại">←</Link>
          <h1>Thanh toán đơn {order.code}</h1>
        </div>
        <div style={{ textAlign: 'center' }}>
          <span className="mut">Số tiền cần trả</span>
          <br />
          <b className="num" style={{ fontSize: 36 }}>{formatVnd(order.total)}</b>
        </div>
        <div className="sb">
          <span>Trạng thái thanh toán</span>
          <span className={`b ${paid ? 'g' : 'y'}`}>{paymentStatusLabel(order.paymentStatus)}</span>
        </div>
        {paid ? (
          <button type="button" className="btn p" onClick={() => void navigate(`/orders/${guestToken}`)}>
            Theo dõi đơn hàng
          </button>
        ) : !activeGateway ? (
          <EmptyState
            title="Chưa hỗ trợ thanh toán trực tuyến"
            description="Vui lòng thanh toán trực tiếp tại quầy hoặc quay lại sau."
          />
        ) : (
          <>
            <fieldset className="col g6" style={{ border: 0, padding: 0, margin: 0 }}>
              <legend className="b7" style={{ marginBottom: 6 }}>Chọn cổng thanh toán</legend>
              {gateways.map((gw) => {
                const selected = gw.provider === activeGateway.provider;
                return (
                  <label key={gw.provider} className={selected ? 'opt on' : 'opt'} style={{ cursor: 'pointer' }}>
                    <span className="row">
                      <input
                        type="radio"
                        name="paymentGateway"
                        value={gw.provider}
                        checked={selected}
                        onChange={() => selectGateway(gw.provider)}
                      />
                      <b>{gw.name}</b>
                    </span>
                    <span className="mut sm">{gw.provider === 'MOMO' ? 'Ví MoMo / QR' : 'VNPAY QR / Thẻ'}</span>
                  </label>
                );
              })}
            </fieldset>

            <p className="mut sm">
              {activeGateway.provider === 'MOMO'
                ? 'Bạn sẽ được chuyển sang MoMo để quét mã QR hoặc xác nhận trên ví MoMo.'
                : 'Thẻ nội địa, thẻ quốc tế và ví ngân hàng được chọn ở bước tiếp theo trên cổng VNPAY.'}
            </p>

            {outOfRange && (
              <p role="alert" className="bad b7">
                Số tiền qua {activeGateway.name} phải từ {formatVnd(activeGateway.minAmount)} đến{' '}
                {formatVnd(activeGateway.maxAmount)}. Vui lòng chọn cổng khác hoặc trả tại quầy.
              </p>
            )}

            {payError && <p role="alert" className="bad b7">{payError}</p>}

            {paymentUrl && (
              <a className="b7 acc" href={paymentUrl}>
                Mở cổng thanh toán {activeGateway.name}
              </a>
            )}
          </>
        )}
      </div>
      {!paid && activeGateway && (
        <div className="ft">
          <button type="button" className="btn a full" disabled={paying || outOfRange} onClick={() => void handleStartGateway()}>
            {paying ? `Đang chuyển sang ${activeGateway.name}...` : `Thanh toán qua ${activeGateway.name}`}
          </button>
        </div>
      )}
    </main>
  );
}
