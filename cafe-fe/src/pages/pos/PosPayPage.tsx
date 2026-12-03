import { useEffect, useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { Link, useNavigate, useParams } from 'react-router';
import {
  Button,
  ErrorState,
  Modal,
  MoneyInput,
  Skeleton,
  Tabs,
} from '../../components/ui';
import { posService } from '../../services/pos.service';
import { ApiRequestError } from '../../services/http';
import { publicOrderService } from '../../services/publicOrder.service';
import type { PaymentProvider, VnpayCreateResponse } from '../../types/customer';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';
import { formatDateTime } from '../../utils/datetime';
import { useSession } from '../../stores/session';
import type { CustomerProfile } from '../../types/customer';
import type { PosOrderResponse } from '../../types/pos';
import { paymentStatusLabel } from '../../utils/labels';
import { calculateChange } from '../../features/pos/change';
import { rememberPosPayment } from '../../utils/posPaymentReturn';

type PayTab = 'CASH' | PaymentProvider;

export function PosPayPage() {
  const { id } = useParams();
  const orderId = Number(id);
  const navigate = useNavigate();
  const qc = useQueryClient();

  const [tab, setTab] = useState<PayTab>('CASH');
  const [tendered, setTendered] = useState(0);
  const [cashInputVersion, setCashInputVersion] = useState(0);
  const [validMoney, setValidMoney] = useState(true);
  const [gatewayAmountOverride, setGatewayAmountOverride] = useState<number | null>(null);
  const [validGatewayAmount, setValidGatewayAmount] = useState(true);
  const [paying, setPaying] = useState(false);
  const [payError, setPayError] = useState('');
  const [gatewayInfo, setGatewayInfo] = useState<VnpayCreateResponse | null>(null);
  const [printOpen, setPrintOpen] = useState(false);
  const [benefitsOpen, setBenefitsOpen] = useState(false);
  const [paymentStep, setPaymentStep] = useState<'benefits' | 'payment'>('benefits');
  const [benefitsBusy, setBenefitsBusy] = useState(false);
  const canEditBenefits = useSession((s) => s.session?.employee.permissions.includes('ORDER_CREATE') ?? false);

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
  const invoiceQuery = useQuery({
    queryKey: ['pos-invoice', orderId],
    queryFn: ({ signal }) => posService.getInvoice(orderId, signal),
    enabled: Number.isSafeInteger(orderId) && orderId > 0,
    refetchInterval: gatewayInfo ? 3000 : false,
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
  const paidSoFar = invoiceQuery.data?.netPaidTotal;
  const hasRemaining = invoiceQuery.data?.remainingAmount != null;
  const remaining = invoiceQuery.data?.remainingAmount ?? 0;
  const changeDue = calculateChange(tendered, remaining);
  const cashSuggestions = [...new Set([10_000, 20_000, 50_000, 100_000, 200_000, 500_000]
    .map(unit => Math.ceil(remaining / unit) * unit)
    .filter(amount => amount > remaining && Number.isSafeInteger(amount)))].sort((a, b) => a - b);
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
    if (!hasRemaining || benefitsBusy || payingRef.current || !validMoney || tendered < remaining || remaining <= 0) return;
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
      await qc.invalidateQueries({ queryKey: ['pos-invoice', orderId] });
      setPrintOpen(true);
    } catch (err) {
      setPayError(err instanceof Error ? err.message : 'Thu tiền thất bại.');
    } finally {
      payingRef.current = false;
      setPaying(false);
    }
  }

  async function handleStartGateway(provider: PaymentProvider) {
    if (!hasRemaining || benefitsBusy || payingRef.current || gatewayOutOfRange || !validGatewayAmount || gatewayAmount <= 0) return;
    // Mở trong thao tác click để tránh trình duyệt chặn popup sau lời gọi API bất đồng bộ.
    const momoWindow = provider === 'MOMO' ? window.open('', '_blank') : null;
    if (momoWindow) momoWindow.opener = null;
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
      if (provider === 'MOMO' && res.txnRef) rememberPosPayment(res.txnRef, orderId);
      if (momoWindow && !momoWindow.closed) {
        try {
          if (res.paymentUrl) momoWindow.location.replace(res.paymentUrl);
          else momoWindow.close();
        } catch {
          // Giao dịch đã tạo; giữ liên kết thủ công thay vì báo tạo giao dịch thất bại.
          momoWindow.close();
        }
      }
    } catch (err) {
      if (momoWindow && !momoWindow.closed) momoWindow.close();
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
      await qc.invalidateQueries({ queryKey: ['pos-invoice', orderId] });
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

  const pendingProviderName = gatewayInfo?.provider === 'MOMO' ? 'MoMo' : 'VNPAY';

  return (
    <>
      <div className="head">
        <div>
          <h1>Thu tiền đơn {order.code}</h1>
          <p className="mut">
            <span className={`b ${order.paymentStatus === 'PAID' ? 'g' : 'y'}`}>{paymentStatusLabel(order.paymentStatus)}</span>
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
            <span className="num">{paidSoFar == null ? '—' : formatVnd(paidSoFar)}</span>
          </div>
          <hr className="hr" />
          <div className="sb">
            <h2>Còn phải thu</h2>
            <b className="num" style={{ fontSize: 34 }}>{hasRemaining ? formatVnd(remaining) : '—'}</b>
          </div>
          {invoiceQuery.isPending ? <p role="status">Đang tải số tiền thanh toán...</p> : invoiceQuery.isError ? <ErrorState description={invoiceQuery.error.message} onRetry={() => void invoiceQuery.refetch()} /> : !hasRemaining && <p role="alert">Máy chủ chưa cung cấp số tiền còn phải thu đã đối soát. Không thể thu tiền; vui lòng liên hệ quản trị viên.</p>}
          <button type="button" className="btn" onClick={() => setPrintOpen(true)}>
            Xem & In hóa đơn (80mm)
          </button>
        </section>

        {order.paymentStatus !== 'PAID' && paymentStep === 'benefits' && (
          <section className="card col">
            <h3>1. Khách hàng & ưu đãi</h3>
            <p className="mut">Chọn khách hàng và áp dụng ưu đãi nếu có trước khi thu tiền. Khách lẻ có thể tiếp tục mà không chọn.</p>
            {canEditBenefits && (
              <button type="button" className="btn" disabled={benefitsBusy || paying} onClick={() => setBenefitsOpen(true)}>
                Khách hàng & ưu đãi
              </button>
            )}
            <button type="button" className="btn a full" disabled={benefitsBusy || paying || benefitsOpen}
              onClick={() => setPaymentStep('payment')}>
              Tiếp tục thanh toán
            </button>
          </section>
        )}
        {order.paymentStatus !== 'PAID' && paymentStep === 'payment' && (
          <section className="card col">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3>2. Hình thức thanh toán</h3>
              <button type="button" className="btn s" disabled={paying || !!gatewayInfo || order.paymentStatus === 'PENDING'}
                onClick={() => setPaymentStep('benefits')}>Quay lại ưu đãi</button>
            </div>
            <Tabs activeId={tab} onChange={(v) => selectTab(v as PayTab)} items={tabItems} />

            {tab === 'CASH' ? (
              <div className="col">
                {!shiftQuery.data && !shiftQuery.isPending && (
                  <p role="alert" className="note y">
                    Chưa có ca két đang mở, không thể thu tiền mặt.{' '}
                    <Link className="underline" to="/pos/open-shift">Mở ca</Link>
                  </p>
                )}
                <MoneyInput key={cashInputVersion} label="Tiền khách đưa" value={tendered} onChange={setTendered} onValidityChange={setValidMoney} />
                {hasRemaining && remaining > 0 && (
                  <div className="flex flex-wrap gap-2" role="group" aria-label="Chọn nhanh tiền khách đưa">
                    {[remaining, ...cashSuggestions].map((amount, index) => (
                      <button key={amount} type="button" className="btn s" disabled={paying}
                        onClick={() => { setTendered(amount); setCashInputVersion(version => version + 1); }}>
                        {index === 0 ? `Vừa đủ · ${formatVnd(amount)}` : formatVnd(amount)}
                      </button>
                    ))}
                  </div>
                )}
                <div className="sb">
                  <h2>Tiền thối lại</h2>
                  <b className="num ok" style={{ fontSize: 34 }}>{hasRemaining ? formatVnd(changeDue) : '—'}</b>
                </div>
                {payError && <p role="alert" className="bad">{payError}</p>}
                <button
                  type="button"
                  className="btn a full"
                  disabled={!hasRemaining || benefitsBusy || !shiftQuery.data || !validMoney || tendered < remaining || remaining <= 0 || paying}
                  onClick={() => void handleCashPay()}
                >
                  {paying ? 'Đang ghi nhận...' : hasRemaining ? `Xác nhận thu ${formatVnd(remaining)}` : 'Xác nhận thu'}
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
                    {hasRemaining && gatewayOutOfRange && (
                      <p role="alert" className="bad">
                        Số tiền qua {activeGateway.name} phải từ {formatVnd(activeGateway.minAmount)} đến{' '}
                        {formatVnd(Math.min(remaining, activeGateway.maxAmount))}.
                      </p>
                    )}
                    {payError && <p role="alert" className="bad">{payError}</p>}
                    <button
                      type="button"
                      className="btn a full"
                      disabled={!hasRemaining || benefitsBusy || paying || remaining <= 0 || !validGatewayAmount || gatewayOutOfRange}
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

      {benefitsOpen && (
        <Modal open title="Khách hàng & ưu đãi" loading={benefitsBusy} onClose={() => setBenefitsOpen(false)}>
          <OrderBenefits order={order} onBusy={setBenefitsBusy}
            blocked={paying || !!gatewayInfo || order.paymentStatus === 'PENDING' || order.paymentStatus === 'PAID' || order.status === 'CANCELLED' || order.status === 'COMPLETED'} />
        </Modal>
      )}

      {printOpen && (
        <Modal
          open
          title={`Hóa đơn ${order.code}`}
          onClose={() => setPrintOpen(false)}
          footer={<Button variant="primary" onClick={() => window.print()}>In hóa đơn 80mm</Button>}
        >
          <div className="receipt-80mm pos-print-receipt mx-auto w-full max-w-[72mm] bg-white px-2 py-4 font-mono text-[12px] leading-relaxed text-black">
            <header className="border-b border-dashed border-black pb-3 text-center">
              <p className="text-lg font-bold tracking-widest">ARTISAN CAFE</p>
              <p className="mt-1 font-bold">{order.paymentStatus === 'PAID' ? 'HÓA ĐƠN THANH TOÁN' : 'PHIẾU TẠM TÍNH'}</p>
            </header>
            <div className="space-y-1 border-b border-dashed border-black py-3">
              <div className="flex justify-between gap-2"><span>Mã đơn</span><strong>{order.code}</strong></div>
              {order.createdAt && <div className="flex justify-between gap-2"><span>Ngày tạo</span><span>{formatDateTime(order.createdAt)}</span></div>}
              <div className="flex justify-between gap-2"><span>Hình thức</span><span>{order.channel === 'DINE_IN' ? 'Tại quán' : 'Mang đi'}</span></div>
            </div>
            <div className="flex justify-between border-b border-dashed border-black py-2 font-bold"><span>Món / SL</span><span>Thành tiền</span></div>
            {order.items.map((item) => (
              <div key={item.id} className="flex justify-between gap-3 py-1">
                <span className="min-w-0 break-words">{item.quantity} × {item.productName} ({item.variantName})</span>
                <span className="shrink-0">{formatVnd(item.lineTotal)}</span>
              </div>
            ))}
            <div className="mt-2 space-y-1 border-t border-dashed border-black pt-2">
              <div className="flex justify-between gap-2"><span>Tạm tính</span><span>{formatVnd(order.subtotal)}</span></div>
              <div className="flex justify-between gap-2"><span>Giảm giá</span><span>-{formatVnd(order.discountAmount)}</span></div>
              <div className="flex justify-between gap-2 border-t border-black pt-2 text-sm font-bold">
                <span>TỔNG CỘNG</span><span>{formatVnd(order.total)}</span>
              </div>
            </div>
            <p className="mt-4 border-t border-dashed border-black pt-3 text-center">Cảm ơn quý khách!<br />Hẹn gặp lại.</p>
          </div>
        </Modal>
      )}
    </>
  );
}

function OrderBenefits({ order, blocked, onBusy }: {
  order: PosOrderResponse;
  blocked: boolean;
  onBusy: (busy: boolean) => void;
}) {
  const qc = useQueryClient();
  const [phone, setPhone] = useState('');
  const [search, setSearch] = useState('');
  // Chỉ hiện danh sách khi nhân viên chủ động tìm.
  const [showResults, setShowResults] = useState(false);
  const [fullName, setFullName] = useState('');
  const emailForm = useForm<{ email: string }>({
    resolver: zodResolver(z.object({ email: z.union([z.literal(''), z.email('Email không hợp lệ.')]) })),
    defaultValues: { email: '' },
  });
  const editEmailForm = useForm<{ email: string }>({
    resolver: zodResolver(z.object({ email: z.string().trim().pipe(z.email('Email không hợp lệ.')) })),
    defaultValues: { email: '' },
  });
  const [emailOpen, setEmailOpen] = useState(false);
  const [emailNotice, setEmailNotice] = useState('');
  const [code, setCode] = useState('');
  const [voucher, setVoucher] = useState('');
  const [points, setPoints] = useState('');
  const [confirmation, setConfirmation] = useState<'points' | 'voucher' | 'promotion' | 'customer' | null>(null);
  const [section, setSection] = useState<'customer' | 'promotion' | 'loyalty'>('customer');
  const customers = useQuery({
    queryKey: ['pos-customers', search],
    queryFn: ({ signal }) => posService.searchCustomers(search, signal),
    enabled: showResults,
  });
  const linkedCustomers = useQuery({
    queryKey: ['pos-customers', ''],
    queryFn: ({ signal }) => posService.searchCustomers('', signal),
    enabled: order.customerId !== null,
  });
  const invoice = useQuery({
    queryKey: ['pos-invoice', order.id],
    queryFn: ({ signal }) => posService.getInvoice(order.id, signal),
  });
  const promotions = useQuery({
    queryKey: ['pos-promotions', order.id],
    queryFn: ({ signal }) => posService.availablePromotions(order.id, signal),
    enabled: !blocked,
  });
  const action = useMutation({
    mutationFn: (fn: () => Promise<unknown>) => fn(),
    onMutate: () => onBusy(true),
    onSuccess: async () => {
      setConfirmation(null);
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['pos-order', order.id] }),
        qc.invalidateQueries({ queryKey: ['pos-orders'] }),
        qc.invalidateQueries({ queryKey: ['pos-invoice', order.id] }),
        qc.invalidateQueries({ queryKey: ['pos-promotions', order.id] }),
        qc.invalidateQueries({ queryKey: ['pos-customers'] }),
        qc.invalidateQueries({ queryKey: ['pos-tables'] }),
      ]);
    },
    onSettled: () => onBusy(false),
    onError: () => {
      setConfirmation(null);
      void qc.invalidateQueries({ queryKey: ['pos-order', order.id] });
      void qc.invalidateQueries({ queryKey: ['pos-invoice', order.id] });
    },
  });
  const emailAction = useMutation({
    mutationFn: ({ id, email }: { id: number; email: string }) => posService.updateCustomerEmail(id, email),
    onMutate: () => { onBusy(true); setEmailNotice(''); },
    onSuccess: async updated => {
      qc.setQueryData(['pos-customer', updated.id], updated);
      setEmailOpen(false);
      setEmailNotice('Đã cập nhật email và gửi email kích hoạt.');
      await qc.invalidateQueries({ queryKey: ['pos-customers'] });
    },
    onError: () => { void qc.invalidateQueries({ queryKey: ['pos-customers'] }); },
    onSettled: () => onBusy(false),
  });
  const resend = useMutation({
    mutationFn: (id: number) => posService.resendCustomerActivation(id),
    onMutate: () => { onBusy(true); setEmailNotice(''); },
    onSuccess: response => setEmailNotice(response.sent
      ? `Đã gửi email kích hoạt${response.maskedEmail ? ` tới ${response.maskedEmail}` : ''}.`
      : 'Chưa gửi được email kích hoạt, vui lòng thử lại.'),
    onError: () => { void qc.invalidateQueries({ queryKey: ['pos-customers'] }); },
    onSettled: () => onBusy(false),
  });
  const disabled = blocked || action.isPending || emailAction.isPending || resend.isPending;
  const customer = [...(customers.data ?? []), ...(linkedCustomers.data ?? [])].find(c => c.id === order.customerId)
    ?? qc.getQueryData<CustomerProfile>(['pos-customer', order.customerId]);
  const pointsUsed = invoice.data?.pointsUsed ?? 0;
  const pointsValid = /^[1-9]\d*$/.test(points) && Number.isSafeInteger(Number(points));
  const voucherValid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(voucher.trim());
  const errorMessage = (error: Error) => {
    if (!(error instanceof ApiRequestError)) return error.message;
    const messages: Record<string, string> = {
      EMAIL_IN_USE: 'Email đã được sử dụng bởi khách hàng khác.',
      EMAIL_SEND_FAILED: 'Chưa gửi được email, thử lại sau. Email có thể đã được cập nhật.',
      CUSTOMER_ALREADY_REGISTERED: 'Khách đã kích hoạt tài khoản và cần tự đổi email.',
      CUSTOMER_NEEDS_COUNTER: 'Nhờ quầy thêm email cho khách để kích hoạt.',
      CUSTOMER_EMAIL_MISMATCH: 'Email không khớp với email đã đăng ký tại quầy.',
    };
    return messages[error.code] ?? error.message;
  };

  function confirm() {
    if (disabled) return;
    if (confirmation === 'points') action.mutate(() => posService.redeemPoints(order.id, Number(points)));
    if (confirmation === 'voucher') action.mutate(() => posService.applyVoucher(order.id, voucher.trim()));
    if (confirmation === 'promotion') action.mutate(() => posService.removePromotion(order.id));
    if (confirmation === 'customer') action.mutate(() => posService.attachCustomer(order.id, null));
  }

  return (
    <div className="col">
      <div className="seg w-full" role="group" aria-label="Khách hàng và ưu đãi">
        <button type="button" aria-pressed={section === 'customer'} onClick={() => setSection('customer')}>Khách hàng</button>
        <button type="button" aria-pressed={section === 'promotion'} onClick={() => setSection('promotion')}>Khuyến mãi</button>
        <button type="button" aria-pressed={section === 'loyalty'} onClick={() => setSection('loyalty')}>Điểm & phiếu</button>
      </div>
      {order.customerId ? (
        <div className="opt">
          <b>{customer?.fullName ?? `Khách #${order.customerId}`}</b>
          {customer ? <span className="b">{customer.tierName} · {customer.pointsBalance} điểm</span>
            : <span className="mut">Tìm SĐT khách để xem hạng và điểm.</span>}
          {customer?.activated === false && customer.registeredByStaff === true && <>
            <span className="b y">Chưa kích hoạt</span>
            <button type="button" className="btn" disabled={disabled} onClick={() => {
              editEmailForm.reset({ email: customer.email ?? '' });
              emailAction.reset();
              setEmailNotice('');
              setEmailOpen(true);
            }}>Thêm/sửa email</button>
            <button type="button" className="btn" disabled={disabled || !customer.email} onClick={() => resend.mutate(customer.id)}>Gửi lại email kích hoạt</button>
          </>}
          <button type="button" className="btn" disabled={disabled || pointsUsed > 0} onClick={() => setConfirmation('customer')}>Gỡ khách</button>
        </div>
      ) : <p className="note">Khách vãng lai · Gắn khách để nhận ưu đãi hạng và đổi điểm.</p>}
      {blocked && <p className="note y">Không thể đổi ưu đãi khi đơn đã kết thúc hoặc đang thanh toán.</p>}
      {action.isError && <p role="alert" className="bad">{action.error.message}</p>}
      {resend.isError && <p role="alert" className="bad">{errorMessage(resend.error)}</p>}
      {emailNotice && <p role="status">{emailNotice}</p>}
      {action.isPending && <p role="status">Đang cập nhật đơn...</p>}
      {invoice.isPending ? <p role="status">Đang tải ưu đãi đã áp dụng...</p>
        : invoice.isError ? <ErrorState description={invoice.error.message} onRetry={() => void invoice.refetch()} />
          : <>
            {invoice.data.discounts.filter(d => d.kind === 'TIER').map(d => (
              <div className="sb" key={d.id}><span>Ưu đãi hạng{customer ? ` ${customer.tierName} ${customer.tierDiscountPercent}%` : ''}</span><span className="num ok">-{formatVnd(d.amount)}</span></div>
            ))}
            {pointsUsed > 0 && <div className="sb"><span>Đã đổi {pointsUsed} điểm</span><span className="num ok">-{formatVnd(invoice.data.pointsDiscount)}</span></div>}
          </>}
      <div className="col" style={{ display: section === 'customer' ? undefined : 'none' }}>
      <label className="f">Số điện thoại khách
        <input className="in" type="tel" value={phone} onChange={e => setPhone(e.target.value)} />
      </label>
      <button type="button" className="btn" disabled={disabled || !phone.trim()} onClick={() => {
        setShowResults(true);
        if (search === phone.trim()) void customers.refetch();
        else setSearch(phone.trim());
      }}>Tìm khách</button>
      {!showResults ? null : customers.isPending ? <p role="status">Đang tìm khách...</p>
        : customers.isError ? <ErrorState description={customers.error.message} onRetry={() => void customers.refetch()} />
          : !customers.data.length ? <p className="note">Không tìm thấy khách. Có thể tạo khách mới.</p>
            : customers.data.map(c => (
              <button type="button" className="btn" key={c.id} disabled={disabled || pointsUsed > 0} onClick={() => {
                qc.setQueryData(['pos-customer', c.id], c);
                action.mutate(() => posService.attachCustomer(order.id, c.id), { onSuccess: () => setShowResults(false) });
              }}>Gắn {c.fullName} · {c.phone} · {c.tierName} · {c.pointsBalance} điểm{c.activated === false && c.registeredByStaff === true ? ' · Chưa kích hoạt' : ''}</button>
            ))}
      <label className="f">Tên khách mới
        <input className="in" value={fullName} onChange={e => setFullName(e.target.value)} />
      </label>
      <label className="f">Số điện thoại khách mới
        <input className="in" type="tel" autoComplete="tel" value={phone} onChange={e => setPhone(e.target.value)} />
      </label>
      <label className="f">Email khách mới (không bắt buộc)
        <input className="in" type="email" {...emailForm.register('email')} />
      </label>
      {emailForm.formState.errors.email && <p role="alert">{emailForm.formState.errors.email.message}</p>}
      <p className="note">Khách sẽ nhận email kích hoạt nếu cung cấp email.</p>
      <Modal open={emailOpen} title="Thêm/sửa email" loading={emailAction.isPending} onClose={() => setEmailOpen(false)}>
        <form className="col" noValidate onSubmit={editEmailForm.handleSubmit(({ email }) => {
          if (customer) emailAction.mutate({ id: customer.id, email });
        })}>
          <label className="f">Email kích hoạt
            <input className="in" type="email" autoComplete="email" {...editEmailForm.register('email')} />
          </label>
          {editEmailForm.formState.errors.email && <p role="alert" className="bad">{editEmailForm.formState.errors.email.message}</p>}
          {emailAction.isError && <p role="alert" className="bad">{errorMessage(emailAction.error)}</p>}
          <p className="note">Lưu email sẽ gửi email kích hoạt cho khách.</p>
          <button type="submit" className="btn a" disabled={emailAction.isPending}>{emailAction.isPending ? 'Đang lưu...' : 'Lưu và gửi email kích hoạt'}</button>
        </form>
      </Modal>
      <button type="button" className="btn" disabled={disabled || !fullName.trim() || !phone.trim()} onClick={() => void emailForm.handleSubmit(({ email }) => action.mutate(async () => {
        const created = await posService.createCustomer({ fullName: fullName.trim(), phone: phone.trim(), ...(email ? { email: email.trim() } : {}) });
        qc.setQueryData(['pos-customer', created.id], created);
        setSearch(phone.trim());
        setShowResults(true);
        setFullName('');
        emailForm.reset();
      }))()}>Tạo khách</button>
      </div>
      <div className="col" style={{ display: section === 'promotion' ? undefined : 'none' }}>
      <h3>Mã ưu đãi</h3>
      <label className="f">Mã ưu đãi
        <input className="in" value={code} onChange={e => setCode(e.target.value)} />
      </label>
      <div className="row">
        <button type="button" className="btn" disabled={disabled || !code.trim()} onClick={() => action.mutate(() => posService.applyPromotion(order.id, { code: code.trim() }))}>Áp mã</button>
        <button type="button" className="btn" disabled={disabled} onClick={() => action.mutate(() => posService.applyPromotion(order.id))}>Chọn ưu đãi tự động</button>
        <button type="button" className="btn d" disabled={disabled} onClick={() => setConfirmation('promotion')}>Gỡ khuyến mãi</button>
      </div>
      {!blocked && (promotions.isPending ? <p role="status">Đang tải khuyến mãi...</p>
        : promotions.isError ? <ErrorState description={promotions.error.message} onRetry={() => void promotions.refetch()} />
          : !promotions.data.length ? <p className="note">Không có khuyến mãi phù hợp.</p>
            : promotions.data.map(p => (
              <button type="button" className="opt" key={p.id} disabled={disabled} onClick={() => action.mutate(() => posService.applyPromotion(order.id, { promotionId: p.id }))}>
                Chọn {p.name} · giảm dự kiến {formatVnd(p.estimatedDiscount)}{p.best ? ' · Tốt nhất' : ''}{p.stackable ? ' · Dùng chung ưu đãi hạng' : ' · Không dùng chung ưu đãi hạng'}
              </button>
            )))}
      </div>
      <div className="col" style={{ display: section === 'loyalty' ? undefined : 'none' }}>
      <label className="f">Số điểm đổi
        <input className="in" type="number" min="1" step="1" value={points} onChange={e => setPoints(e.target.value)} />
      </label>
      <p className="note">Chỉ đổi điểm một lần ngay trước thu tiền. Không thể gỡ điểm đã đổi trừ khi hủy đơn.</p>
      <button type="button" className="btn" disabled={disabled || !order.customerId || !pointsValid || pointsUsed > 0 || !invoice.isSuccess} onClick={() => setConfirmation('points')}>Đổi điểm</button>
      <label className="f">Mã phiếu quà
        <input className="in" value={voucher} onChange={e => setVoucher(e.target.value)} placeholder="Mã UUID trên phiếu quà" />
      </label>
      <button type="button" className="btn" disabled={disabled || !order.customerId || !voucherValid} onClick={() => setConfirmation('voucher')}>Áp phiếu quà</button>
      </div>
      <Modal open={confirmation !== null} role="alertdialog"
        title={confirmation === 'points' ? 'Xác nhận đổi điểm' : confirmation === 'voucher' ? 'Sử dụng phiếu quà' : confirmation === 'customer' ? 'Gỡ khách khỏi đơn' : 'Gỡ khuyến mãi'}
        description={confirmation === 'points'
          ? `Đổi ${points} điểm cho đơn này? Điểm đã đổi không thể gỡ trừ khi hủy đơn.`
          : confirmation === 'voucher' ? 'Phiếu quà sẽ được áp dụng vào đơn và tổng tiền sẽ được tính lại.'
            : confirmation === 'customer' ? 'Gỡ khách hàng khỏi đơn? Các ưu đãi liên quan sẽ được tính lại.'
              : 'Gỡ khuyến mãi đang áp dụng? Tổng tiền của đơn sẽ được tính lại.'}
        loading={action.isPending} onClose={() => { if (!action.isPending) setConfirmation(null); }}
        footer={<>
          <Button variant="secondary" disabled={action.isPending} onClick={() => setConfirmation(null)}>Quay lại</Button>
          <Button variant={confirmation === 'promotion' || confirmation === 'customer' ? 'danger' : 'primary'}
            loading={action.isPending} onClick={confirm}>
            {confirmation === 'points' ? 'Xác nhận đổi điểm' : confirmation === 'voucher' ? 'Áp phiếu quà' : confirmation === 'customer' ? 'Gỡ khách' : 'Gỡ khuyến mãi'}
          </Button>
        </>}>
        <p className="text-sm text-[var(--color-text-muted)]">Vui lòng kiểm tra thông tin trước khi xác nhận.</p>
      </Modal>
    </div>
  );
}
