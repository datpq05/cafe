import { useEffect, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate, useParams } from 'react-router';
import {
  Button,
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
      <div className="mx-auto w-full max-w-lg">
        <Skeleton title="Đang tải thông tin thanh toán" />
      </div>
    );
  }

  if (orderQuery.isError) {
    return (
      <div className="mx-auto w-full max-w-lg">
        <ErrorState description={orderQuery.error.message} onRetry={() => void orderQuery.refetch()} />
      </div>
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
    <>
      <div className="head">
        <div>
          <h1>Thu tiền đơn {order.code}</h1>
          <p className="mut">
            <span className={`b ${order.paymentStatus === 'PAID' ? 'g' : 'y'}`}>{order.paymentStatus}</span>
          </p>
        </div>
        <div className="row">
          {order.paymentStatus !== 'PAID' && (
            <Link className="btn" to={`/pos/split/${orderId}`}>
              Tách / Gộp đơn
            </Link>
          )}
          <Link className="btn" to="/pos">
            Về bán hàng
          </Link>
        </div>
      </div>

      <div className="two">
        <section className="card col">
          <div className="sb">
            <span>Tạm tính</span>
            <span className="num">{formatVnd(order.subtotal)}</span>
          </div>
          <div className="sb">
            <span>Giảm giá</span>
            <span className="num ok">-{formatVnd(order.discountAmount)}</span>
          </div>
          <div className="sb">
            <span>Đã thu</span>
            <span className="num">{formatVnd(paidSoFar)}</span>
          </div>
          <hr className="hr" />
          <div className="sb">
            <h2>Còn phải thu</h2>
            <b className="num" style={{ fontSize: 34 }}>{formatVnd(remaining)}</b>
          </div>
          {order.paymentStatus !== 'PAID' && (
            <button type="button" className="btn" onClick={() => setDiscountOpen(true)}>
              Giảm giá tay (PIN)
            </button>
          )}
          <button type="button" className="btn" onClick={() => setPrintOpen(true)}>
            Xem & In hóa đơn (80mm)
          </button>
        </section>

        {order.paymentStatus !== 'PAID' && (
          <section className="card col">
            <h3>Hình thức</h3>
            <Tabs activeId={tab} onChange={(v) => selectTab(v as PayTab)} items={tabItems} />

            {tab === 'CASH' ? (
              <div className="col">
                {!shiftQuery.data && !shiftQuery.isPending && (
                  <p role="alert" className="note y">
                    Chưa có ca két đang mở, không thể thu tiền mặt.{' '}
                    <Link className="underline" to="/pos/open-shift">Mở ca</Link>
                  </p>
                )}
                <MoneyInput label="Tiền khách đưa" value={tendered} onChange={setTendered} onValidityChange={setValidMoney} />
                <div className="sb">
                  <h2>Tiền thối lại</h2>
                  <b className="num ok" style={{ fontSize: 34 }}>{formatVnd(changeDue)}</b>
                </div>
                {payError && <p role="alert" className="bad">{payError}</p>}
                <button
                  type="button"
                  className="btn a full"
                  disabled={!shiftQuery.data || !validMoney || tendered < remaining || remaining <= 0 || paying}
                  onClick={() => void handleCashPay()}
                >
                  {paying ? 'Đang ghi nhận...' : `Xác nhận thu ${formatVnd(remaining)}`}
                </button>
              </div>
            ) : activeGateway ? (
              <div className="col">
                {gatewayInfo && (gatewayInfo.provider ?? 'VNPAY') === activeGateway.provider ? (
                  <>
                    <p className="note">
                      Đang chờ khách thanh toán {pendingProviderName} mã {gatewayInfo.txnRef} ({formatVnd(gatewayInfo.amount)})
                    </p>
                    <div className="row sm">
                      <a className="btn s" href={gatewayInfo.paymentUrl} target="_blank" rel="noreferrer">
                        Mở trang {pendingProviderName}
                      </a>
                      {gatewayInfo.qrCodeUrl && (
                        <a className="btn s" href={gatewayInfo.qrCodeUrl} target="_blank" rel="noreferrer">
                          Mở mã QR {pendingProviderName}
                        </a>
                      )}
                    </div>
                    {payError && <p role="alert" className="bad">{payError}</p>}
                    <button type="button" className="btn d full" disabled={paying} onClick={() => void handleCancelGateway()}>
                      {paying ? 'Đang tra cứu hủy...' : `Hủy chờ ${pendingProviderName}`}
                    </button>
                  </>
                ) : (
                  <>
                    {gatewayInfo && (
                      <p role="status" className="note y">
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
                      <p role="alert" className="bad">
                        Số tiền qua {activeGateway.name} phải từ {formatVnd(activeGateway.minAmount)} đến{' '}
                        {formatVnd(Math.min(remaining, activeGateway.maxAmount))}.
                      </p>
                    )}
                    {payError && <p role="alert" className="bad">{payError}</p>}
                    <button
                      type="button"
                      className="btn a full"
                      disabled={paying || remaining <= 0 || !validGatewayAmount || gatewayOutOfRange}
                      onClick={() => void handleStartGateway(activeGateway.provider)}
                    >
                      {paying ? `Đang tạo mã ${activeGateway.name}...` : `Tạo mã thanh toán ${activeGateway.name}`}
                    </button>
                  </>
                )}
              </div>
            ) : null}
          </section>
        )}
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
    </>
  );
}
