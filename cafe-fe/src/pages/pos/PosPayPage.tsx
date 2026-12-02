import { useEffect, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate, useParams } from 'react-router';
import {
  Badge,
  Button,
  Card,
  ErrorState,
  Input,
  Modal,
  MoneyInput,
  PinDialog,
  Skeleton,
  Tabs,
  type PinSubmitPayload,
} from '../../components/ui';
import { posService } from '../../services/pos.service';
import { publicOrderService } from '../../services/publicOrder.service';
import type { PaymentProvider, VnpayCreateResponse } from '../../types/customer';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';

type PayTab = 'CASH' | PaymentProvider;

export function PosPayPage() {
  const { id } = useParams();
  const orderId = Number(id);
  const navigate = useNavigate();
  const qc = useQueryClient();

  const [tab, setTab] = useState<PayTab>('CASH');
  const [tendered, setTendered] = useState(0);
  const [validMoney, setValidMoney] = useState(true);
  const [gatewayAmountOverride, setGatewayAmountOverride] = useState<number | null>(null);
  const [validGatewayAmount, setValidGatewayAmount] = useState(true);
  const [paying, setPaying] = useState(false);
  const [payError, setPayError] = useState('');
  const [gatewayInfo, setGatewayInfo] = useState<VnpayCreateResponse | null>(null);
  const [discountOpen, setDiscountOpen] = useState(false);
  const [discountAmount, setDiscountAmount] = useState(10_000);
  const [discountReason, setDiscountReason] = useState('');
  const [pinError, setPinError] = useState('');
  const [printOpen, setPrintOpen] = useState(false);

  const cashKeyRef = useRef(createIdempotencyKey());
  const gatewayKeyRef = useRef<Record<PaymentProvider, string>>({
    VNPAY: createIdempotencyKey(),
    MOMO: createIdempotencyKey(),
  });
  const payingRef = useRef(false);

  const orderQuery = useQuery({
    queryKey: ['pos-order', orderId],
    queryFn: ({ signal }) => posService.getOrder(orderId, signal),
    enabled: Number.isSafeInteger(orderId) && orderId > 0,
    refetchInterval: gatewayInfo ? 3000 : false,
  });

  const shiftQuery = useQuery({
    queryKey: ['pos-cash-shift', 'POS-1'],
    queryFn: ({ signal }) => posService.currentCashShift('POS-1', signal),
    retry: false,
  });

  const gatewaysQuery = useQuery({
    queryKey: ['public-payment-gateways'],
    queryFn: ({ signal }) => publicOrderService.listPaymentGateways(signal),
    retry: false,
  });

  useEffect(() => {
    if (orderQuery.data?.paymentStatus === 'PAID' && gatewayInfo) {
      void navigate(`/pos/orders/${orderId}`);
    }
  }, [orderQuery.data?.paymentStatus, gatewayInfo, orderId, navigate]);

  if (orderQuery.isPending) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <Skeleton title="Đang tải thông tin thanh toán" />
      </main>
    );
  }

  if (orderQuery.isError) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <ErrorState description={orderQuery.error.message} onRetry={() => void orderQuery.refetch()} />
      </main>
    );
  }

  const order = orderQuery.data;
  const paidSoFar = order.payments.filter((p) => p.status === 'PAID').reduce((s, p) => s + p.amount, 0);
  const remaining = Math.max(0, order.total - paidSoFar);
  const changeDue = Math.max(0, tendered - remaining);
  const gateways = gatewaysQuery.data ?? [];
  const gatewayAmount = gatewayAmountOverride ?? remaining;

  const tabItems = [
    { id: 'CASH', label: 'Tiền mặt' },
    ...gateways.map((gw) => ({
      id: gw.provider,
      label: gw.provider === 'MOMO' ? 'MoMo QR' : 'VNPAY QR',
    })),
  ];

  const activeGateway = tab === 'CASH' ? null : gateways.find((gw) => gw.provider === tab) ?? null;
  const gatewayOutOfRange =
    activeGateway != null &&
    (gatewayAmount <= 0 ||
      gatewayAmount > remaining ||
      gatewayAmount < activeGateway.minAmount ||
      gatewayAmount > activeGateway.maxAmount);

  function selectTab(nextTab: PayTab) {
    setTab(nextTab);
    setPayError('');
    setGatewayAmountOverride(null);
  }

  async function handleCashPay() {
    if (payingRef.current || !validMoney || tendered < remaining || remaining <= 0) return;
    payingRef.current = true;
    setPaying(true);
    setPayError('');
    try {
      await posService.payOrder(
        orderId,
        { method: 'CASH', amount: remaining, tendered, register: 'POS-1' },
        cashKeyRef.current,
      );
      cashKeyRef.current = createIdempotencyKey();
      await qc.invalidateQueries({ queryKey: ['pos-order', orderId] });
      setPrintOpen(true);
    } catch (err) {
      setPayError(err instanceof Error ? err.message : 'Thu tiền thất bại.');
    } finally {
      payingRef.current = false;
      setPaying(false);
    }
  }

  async function handleStartGateway(provider: PaymentProvider) {
    if (payingRef.current || gatewayOutOfRange || !validGatewayAmount || gatewayAmount <= 0) return;
    payingRef.current = true;
    setPaying(true);
    setPayError('');
    try {
      const amountArg = gatewayAmount !== remaining ? gatewayAmount : undefined;
      const key = gatewayKeyRef.current[provider];
      const res =
        provider === 'MOMO'
          ? await posService.createMomo(orderId, 'POS-1', key, amountArg)
          : await posService.createVnpay(orderId, 'POS-1', key, amountArg);
      gatewayKeyRef.current[provider] = createIdempotencyKey();
      setGatewayInfo({ ...res, provider: res.provider ?? provider });
    } catch (err) {
      const gwName = provider === 'MOMO' ? 'MoMo' : 'VNPAY';
      setPayError(err instanceof Error ? err.message : `Không tạo được mã ${gwName}.`);
    } finally {
      payingRef.current = false;
      setPaying(false);
    }
  }

  async function handleCancelGateway() {
    if (!gatewayInfo || payingRef.current) return;
    payingRef.current = true;
    setPaying(true);
    setPayError('');
    try {
      const cancelled = await posService.cancelPayment(gatewayInfo.paymentId);
      setGatewayInfo(null);
      await qc.invalidateQueries({ queryKey: ['pos-order', orderId] });
      if (cancelled.status === 'PAID') {
        void navigate(`/pos/orders/${orderId}`);
      }
    } catch (err) {
      setPayError(err instanceof Error ? err.message : 'Không hủy được giao dịch đang chờ.');
    } finally {
      payingRef.current = false;
      setPaying(false);
    }
  }

  async function handleDiscountPin(payload: PinSubmitPayload) {
    if (!discountReason.trim()) {
      setPinError('Nhập lý do giảm giá trước khi xác nhận.');
      return;
    }
    setPinError('');
    try {
      const approval = await posService.approvePin({
        employeeCode: payload.employeeCode ?? '',
        pin: payload.pin,
        permission: 'ORDER_DISCOUNT',
        target: `Giảm giá đơn ${order.code}`,
      });
      await posService.addManualDiscount(orderId, {
        amount: discountAmount,
        reason: discountReason.trim(),
        approvalToken: approval.approvalToken,
      });
      setDiscountOpen(false);
      await qc.invalidateQueries({ queryKey: ['pos-order', orderId] });
    } catch (err) {
      setPinError(err instanceof Error ? err.message : 'Duyệt PIN giảm giá không thành công.');
    }
  }

  const pendingProviderName = gatewayInfo?.provider === 'MOMO' ? 'MoMo' : 'VNPAY';

  return (
    <main className="mx-auto grid max-w-lg gap-4 p-4">
      <div className="flex items-center justify-between">
        <h1 className="font-serif text-2xl font-bold">Thu tiền đơn {order.code}</h1>
        <Badge variant={order.paymentStatus === 'PAID' ? 'success' : 'warning'}>{order.paymentStatus}</Badge>
      </div>

      <Card>
        <div className="grid gap-1 text-sm">
          <div className="flex justify-between">
            <span>Tạm tính</span>
            <span>{formatVnd(order.subtotal)}</span>
          </div>
          <div className="flex justify-between">
            <span>Giảm giá</span>
            <span>-{formatVnd(order.discountAmount)}</span>
          </div>
          <div className="flex justify-between">
            <span>Đã thu</span>
            <span>{formatVnd(paidSoFar)}</span>
          </div>
          <div className="flex justify-between border-t border-[var(--color-border)] pt-2 text-lg font-bold">
            <span>Còn phải thu</span>
            <span>{formatVnd(remaining)}</span>
          </div>
        </div>
      </Card>

      {order.paymentStatus !== 'PAID' && (
        <>
          <div className="flex flex-wrap gap-2">
            <Button size="sm" variant="secondary" onClick={() => setDiscountOpen(true)}>
              Giảm giá tay (PIN)
            </Button>
            <Link className="inline-flex items-center px-3 text-sm font-semibold underline" to={`/pos/split/${orderId}`}>
              Tách / Gộp đơn
            </Link>
          </div>

          <Tabs
            activeId={tab}
            onChange={(v) => selectTab(v as PayTab)}
            items={tabItems}
          />

          <Card>
            {tab === 'CASH' ? (
              <div className="grid gap-3">
                {!shiftQuery.data && !shiftQuery.isPending && (
                  <p role="alert" className="text-sm text-[var(--color-danger)]">
                    Chưa có ca két đang mở, không thể thu tiền mặt.{' '}
                    <Link className="underline" to="/pos/open-shift">Mở ca</Link>
                  </p>
                )}
                <MoneyInput label="Tiền khách đưa" value={tendered} onChange={setTendered} onValidityChange={setValidMoney} />
                <div className="flex justify-between text-base font-semibold">
                  <span>Tiền thối lại</span>
                  <span>{formatVnd(changeDue)}</span>
                </div>
                {payError && <p role="alert" className="text-sm text-[var(--color-danger)]">{payError}</p>}
                <Button
                  variant="primary"
                  disabled={!shiftQuery.data || !validMoney || tendered < remaining || remaining <= 0 || paying}
                  onClick={() => void handleCashPay()}
                >
                  {paying ? 'Đang ghi nhận...' : `Xác nhận thu ${formatVnd(remaining)}`}
                </Button>
              </div>
            ) : activeGateway ? (
              <div className="grid gap-3">
                {gatewayInfo && (gatewayInfo.provider ?? 'VNPAY') === activeGateway.provider ? (
                  <>
                    <p className="text-sm font-semibold">
                      Đang chờ khách thanh toán {pendingProviderName} mã {gatewayInfo.txnRef} ({formatVnd(gatewayInfo.amount)})
                    </p>
                    <div className="flex flex-wrap gap-3 text-sm">
                      <a className="underline" href={gatewayInfo.paymentUrl} target="_blank" rel="noreferrer">
                        Mở trang {pendingProviderName}
                      </a>
                      {gatewayInfo.qrCodeUrl && (
                        <a className="underline" href={gatewayInfo.qrCodeUrl} target="_blank" rel="noreferrer">
                          Mở mã QR {pendingProviderName}
                        </a>
                      )}
                    </div>
                    {payError && <p role="alert" className="text-sm text-[var(--color-danger)]">{payError}</p>}
                    <Button variant="danger" disabled={paying} onClick={() => void handleCancelGateway()}>
                      {paying ? 'Đang tra cứu hủy...' : `Hủy chờ ${pendingProviderName}`}
                    </Button>
                  </>
                ) : (
                  <>
                    {gatewayInfo && (
                      <p role="status" className="text-sm text-[var(--color-muted)]">
                        Đơn đang có giao dịch {pendingProviderName} ({gatewayInfo.txnRef}) chờ xử lý. Tạo mã {activeGateway.name} sẽ tự tra cứu & hủy giao dịch cũ trước.
                      </p>
                    )}
                    <MoneyInput
                      label={`Số tiền thu qua ${activeGateway.name}`}
                      value={gatewayAmount}
                      onChange={setGatewayAmountOverride}
                      onValidityChange={setValidGatewayAmount}
                    />
                    {gatewayOutOfRange && (
                      <p role="alert" className="text-sm text-[var(--color-danger)]">
                        Số tiền qua {activeGateway.name} phải từ {formatVnd(activeGateway.minAmount)} đến{' '}
                        {formatVnd(Math.min(remaining, activeGateway.maxAmount))}.
                      </p>
                    )}
                    {payError && <p role="alert" className="text-sm text-[var(--color-danger)]">{payError}</p>}
                    <Button
                      variant="primary"
                      disabled={paying || remaining <= 0 || !validGatewayAmount || gatewayOutOfRange}
                      onClick={() => void handleStartGateway(activeGateway.provider)}
                    >
                      {paying ? `Đang tạo mã ${activeGateway.name}...` : `Tạo mã thanh toán ${activeGateway.name}`}
                    </Button>
                  </>
                )}
              </div>
            ) : null}
          </Card>
        </>
      )}

      <div className="flex flex-wrap gap-2">
        <Button variant="secondary" onClick={() => setPrintOpen(true)}>
          Xem & In hóa đơn (80mm)
        </Button>
        <Link className="inline-flex items-center px-3 text-sm font-semibold underline" to="/pos">
          Về bán hàng
        </Link>
      </div>

      <PinDialog
        open={discountOpen}
        requireEmployeeCode
        title="Duyệt giảm giá tay"
        description="Nhập mã nhân viên và PIN quản lý có quyền ORDER_DISCOUNT."
        error={pinError}
        onCancel={() => setDiscountOpen(false)}
        onSubmit={(p) => void handleDiscountPin(p)}
      />

      {discountOpen && (
        <Modal open title="Thông tin giảm giá tay" onClose={() => setDiscountOpen(false)}>
          <div className="grid gap-3">
            <MoneyInput label="Số tiền giảm" value={discountAmount} onChange={setDiscountAmount} />
            <Input label="Lý do giảm giá" value={discountReason} onChange={(e) => setDiscountReason(e.target.value)} />
          </div>
        </Modal>
      )}

      {printOpen && (
        <Modal
          open
          title={`Hóa đơn ${order.code}`}
          onClose={() => setPrintOpen(false)}
          footer={<Button variant="primary" onClick={() => window.print()}>In hóa đơn 80mm</Button>}
        >
          <div className="receipt-80mm grid gap-2 text-xs font-mono">
            <p className="text-center font-bold">ARTISAN CAFE</p>
            <p>Đơn: {order.code}</p>
            {order.items.map((item) => (
              <div key={item.id} className="flex justify-between">
                <span>{item.quantity}x {item.productName} ({item.variantName})</span>
                <span>{formatVnd(item.lineTotal)}</span>
              </div>
            ))}
            <div className="flex justify-between border-t pt-1 font-bold">
              <span>Tổng thanh toán</span>
              <span>{formatVnd(order.total)}</span>
            </div>
          </div>
        </Modal>
      )}
    </main>
  );
}
