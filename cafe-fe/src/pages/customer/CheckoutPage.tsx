import { useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { Badge, Button, Card, EmptyState, Input, Skeleton, Toast } from '../../components/ui';
import { useCartPreview } from '../../features/menu/queries';
import { ApiRequestError } from '../../services/http';
import { publicOrderService } from '../../services/publicOrder.service';
import { useCart } from '../../stores/cart';
import { useCustomerSession } from '../../stores/customerSession';
import type { OrderChannel, PublicOrderResponse } from '../../types/customer';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';

export function CheckoutPage() {
  const navigate = useNavigate();
  const { cartItems, clear } = useCart();
  const { lines, subtotal } = useCartPreview();
  const { session, qrTable, setQrTable, setLastGuestToken } = useCustomerSession();

  const [channel, setChannel] = useState<OrderChannel>(qrTable ? 'DINE_IN' : 'TAKEAWAY');
  const [guestName, setGuestName] = useState(session?.customer.fullName ?? '');
  const [guestPhone, setGuestPhone] = useState(session?.customer.phone ?? '');
  const [note, setNote] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [priceChangedMsg, setPriceChangedMsg] = useState('');
  const [createdOrder, setCreatedOrder] = useState<PublicOrderResponse | null>(null);

  const [promoCode, setPromoCode] = useState('');
  const [pointsInput, setPointsInput] = useState('');
  const [voucherCode, setVoucherCode] = useState('');
  const [discountError, setDiscountError] = useState('');
  const [discountNotice, setDiscountNotice] = useState('');
  const [applyingDiscount, setApplyingDiscount] = useState(false);

  const createKeyRef = useRef<string>(createIdempotencyKey());
  const pendingQueries = lines.some((l) => l.query.isPending);
  const unavailable = lines.some((l) => l.amount === null && !l.line.optionIds.length && !l.query.isPending);

  async function handleCreateOrder() {
    if (!cartItems.length || unavailable) return;
    setSubmitting(true);
    setErrorMsg('');
    setPriceChangedMsg('');
    try {
      const effectiveChannel: OrderChannel = channel === 'DINE_IN' && qrTable ? 'DINE_IN' : 'TAKEAWAY';
      const order = await publicOrderService.createOrder(
        {
          channel: effectiveChannel,
          qrToken: effectiveChannel === 'DINE_IN' ? qrTable?.qrToken : undefined,
          guestName: guestName.trim() || undefined,
          guestPhone: guestPhone.trim() || undefined,
          note: note.trim() || undefined,
          expectedTotal: subtotal ?? undefined,
          items: cartItems.map((line) => ({
            variantId: line.variantId,
            quantity: line.quantity,
            note: line.notes || undefined,
            optionValueIds: line.optionIds,
          })),
        },
        createKeyRef.current,
      );
      setLastGuestToken(order.guestToken);
      setCreatedOrder(order);
      clear();
    } catch (err) {
      if (err instanceof ApiRequestError && err.code === 'PRICE_CHANGED') {
        setPriceChangedMsg(err.message || 'Giá món đã thay đổi trên hệ thống. Vui lòng kiểm tra lại và xác nhận đặt lại.');
        createKeyRef.current = createIdempotencyKey();
        await Promise.all(lines.map((l) => l.query.refetch()));
      } else {
        setErrorMsg(err instanceof Error ? err.message : 'Không thể tạo đơn hàng.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  async function handleApplyPromo() {
    if (!createdOrder || !promoCode.trim()) return;
    setApplyingDiscount(true);
    setDiscountError('');
    setDiscountNotice('');
    try {
      const updated = await publicOrderService.applyPromotion(createdOrder.guestToken, promoCode);
      setCreatedOrder(updated);
      setDiscountNotice('Đã áp mã khuyến mãi.');
    } catch (err) {
      setDiscountError(err instanceof Error ? err.message : 'Không áp dụng được mã khuyến mãi.');
    } finally {
      setApplyingDiscount(false);
    }
  }

  async function handleRemovePromo() {
    if (!createdOrder) return;
    setApplyingDiscount(true);
    setDiscountError('');
    try {
      const updated = await publicOrderService.removePromotion(createdOrder.guestToken);
      setCreatedOrder(updated);
      setPromoCode('');
      setDiscountNotice('Đã gỡ mã khuyến mãi.');
    } catch (err) {
      setDiscountError(err instanceof Error ? err.message : 'Không gỡ được khuyến mãi.');
    } finally {
      setApplyingDiscount(false);
    }
  }

  async function handleRedeemPoints() {
    if (!createdOrder) return;
    const pts = Number(pointsInput);
    if (!Number.isSafeInteger(pts) || pts <= 0) {
      setDiscountError('Số điểm muốn đổi phải là số nguyên dương.');
      return;
    }
    setApplyingDiscount(true);
    setDiscountError('');
    setDiscountNotice('');
    try {
      const updated = await publicOrderService.redeemPoints(createdOrder.guestToken, pts);
      setCreatedOrder(updated);
      setDiscountNotice(`Đã đổi ${pts} điểm.`);
    } catch (err) {
      setDiscountError(err instanceof Error ? err.message : 'Không đổi được điểm.');
    } finally {
      setApplyingDiscount(false);
    }
  }

  async function handleApplyVoucher() {
    if (!createdOrder || !voucherCode.trim()) return;
    setApplyingDiscount(true);
    setDiscountError('');
    setDiscountNotice('');
    try {
      const updated = await publicOrderService.applyVoucher(createdOrder.guestToken, voucherCode);
      setCreatedOrder(updated);
      setDiscountNotice('Đã áp phiếu quà.');
    } catch (err) {
      setDiscountError(err instanceof Error ? err.message : 'Không áp dụng được phiếu quà.');
    } finally {
      setApplyingDiscount(false);
    }
  }

  if (createdOrder) {
    return (
      <main className="mx-auto grid max-w-lg gap-4 p-4">
        <h1 className="font-serif text-2xl font-bold">Xác nhận & Thanh toán đơn {createdOrder.code}</h1>
        <Card>
          <div className="grid gap-2">
            <div className="flex items-center justify-between">
              <span>Hình thức</span>
              <Badge>{createdOrder.channel === 'DINE_IN' ? `Tại bàn ${createdOrder.tableCode ?? ''}` : 'Mang đi'}</Badge>
            </div>
            <div className="flex justify-between text-sm">
              <span>Tạm tính</span>
              <span>{formatVnd(createdOrder.subtotal)}</span>
            </div>
            <div className="flex justify-between text-sm">
              <span>Giảm giá</span>
              <span>-{formatVnd(createdOrder.discountAmount)}</span>
            </div>
            <div className="flex justify-between border-t border-[var(--color-border)] pt-2 text-lg font-bold">
              <span>Tổng cần trả</span>
              <span>{formatVnd(createdOrder.total)}</span>
            </div>
          </div>
        </Card>

        <Card>
          <div className="grid gap-3">
            <h2 className="font-semibold">Ưu đãi & điểm thưởng</h2>
            <div className="flex gap-2 items-end">
              <div className="flex-1">
                <Input label="Mã khuyến mãi" value={promoCode} onChange={(e) => setPromoCode(e.target.value)} placeholder="VD: GIAM10" />
              </div>
              <Button disabled={applyingDiscount || !promoCode.trim()} onClick={() => void handleApplyPromo()}>
                Áp mã
              </Button>
              {createdOrder.discountAmount > 0 && (
                <Button variant="ghost" disabled={applyingDiscount} onClick={() => void handleRemovePromo()}>
                  Gỡ mã
                </Button>
              )}
            </div>
            {session && (
              <>
                <div className="flex gap-2 items-end">
                  <div className="flex-1">
                    <Input label="Đổi điểm" type="number" value={pointsInput} onChange={(e) => setPointsInput(e.target.value)} placeholder="Số điểm" />
                  </div>
                  <Button disabled={applyingDiscount} onClick={() => void handleRedeemPoints()}>
                    Đổi điểm
                  </Button>
                </div>
                <div className="flex gap-2 items-end">
                  <div className="flex-1">
                    <Input label="Mã phiếu quà (UUID)" value={voucherCode} onChange={(e) => setVoucherCode(e.target.value)} />
                  </div>
                  <Button disabled={applyingDiscount || !voucherCode.trim()} onClick={() => void handleApplyVoucher()}>
                    Dùng phiếu
                  </Button>
                </div>
              </>
            )}
            {discountError && <p role="alert" className="text-sm text-[var(--color-danger)]">{discountError}</p>}
            {discountNotice && <Toast variant="success" message={discountNotice} onClose={() => setDiscountNotice('')} />}
          </div>
        </Card>

        <Card>
          <div className="grid gap-3">
            <h2 className="font-semibold">Chọn phương thức thanh toán</h2>
            <Button variant="primary" onClick={() => void navigate(`/pay/${createdOrder.guestToken}`)}>
              Thanh toán VNPAY · {formatVnd(createdOrder.total)}
            </Button>
            {createdOrder.channel === 'DINE_IN' && (
              <Button variant="secondary" onClick={() => void navigate(`/orders/${createdOrder.guestToken}`)}>
                Trả tại quầy sau (theo dõi đơn ngay)
              </Button>
            )}
          </div>
        </Card>
      </main>
    );
  }

  return (
    <main className="mx-auto grid max-w-lg gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Đặt món</h1>
      {qrTable && (
        <Card>
          <div className="flex items-center justify-between gap-2">
            <div>
              <p className="text-xs text-[var(--color-muted)]">Đang gắn bàn QR</p>
              <p className="font-semibold">Bàn {qrTable.code} · {qrTable.area}</p>
            </div>
            <div className="flex gap-2">
              <Button size="sm" variant={channel === 'DINE_IN' ? 'primary' : 'secondary'} onClick={() => setChannel('DINE_IN')}>
                Tại bàn
              </Button>
              <Button size="sm" variant={channel === 'TAKEAWAY' ? 'primary' : 'secondary'} onClick={() => setChannel('TAKEAWAY')}>
                Mang đi
              </Button>
              <Button size="sm" variant="ghost" onClick={() => { setQrTable(null); setChannel('TAKEAWAY'); }}>
                Bỏ bàn
              </Button>
            </div>
          </div>
        </Card>
      )}

      {!cartItems.length ? (
        <>
          <EmptyState
            title="Giỏ hàng đang trống"
            description="Hãy chọn món trong thực đơn trước khi đặt đơn."
            actionLabel="Xem thực đơn"
            onAction={() => void navigate('/menu')}
          />
          <Button variant="primary" disabled>
            Xác nhận đặt món
          </Button>
        </>
      ) : (
        <>
          <Card>
            <div className="grid gap-2">
              <h2 className="font-semibold">Món đã chọn</h2>
              {pendingQueries && <Skeleton title="Đang kiểm tra giá món mới nhất" />}
              {lines.map(({ line, product, amount }) => {
                const variant = product?.variants.find((v) => v.id === line.variantId);
                return (
                  <div key={`${line.productId}-${line.variantId}-${line.notes}`} className="flex justify-between text-sm">
                    <span>
                      {line.quantity} × {product?.name ?? `Món #${line.productId}`} {variant ? `(${variant.name})` : ''}
                    </span>
                    <span>{amount !== null ? formatVnd(amount) : 'Chờ xác nhận'}</span>
                  </div>
                );
              })}
              <div className="flex justify-between border-t border-[var(--color-border)] pt-2 font-semibold">
                <span>Tạm tính</span>
                <span>{subtotal !== null ? formatVnd(subtotal) : 'Chưa xác định'}</span>
              </div>
            </div>
          </Card>

          <Card>
            <div className="grid gap-3">
              <Input label="Tên khách hàng" value={guestName} onChange={(e) => setGuestName(e.target.value)} />
              <Input label="Số điện thoại" value={guestPhone} onChange={(e) => setGuestPhone(e.target.value)} />
              <Input label="Ghi chú đơn hàng" value={note} onChange={(e) => setNote(e.target.value)} />
            </div>
          </Card>

          {priceChangedMsg && (
            <div role="alert" className="rounded-[var(--radius-md)] border border-[var(--color-warning)] bg-[var(--color-card)] p-3 text-sm">
              <p className="font-semibold">{priceChangedMsg}</p>
            </div>
          )}
          {errorMsg && (
            <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">
              {errorMsg}
            </p>
          )}

          <div className="flex gap-2">
            <Button variant="primary" fullWidth disabled={!cartItems.length || unavailable || submitting} onClick={() => void handleCreateOrder()}>
              {submitting ? 'Đang tạo đơn...' : priceChangedMsg ? 'Xác nhận đặt theo giá mới' : 'Xác nhận đặt món'}
            </Button>
          </div>
          <Link className="text-center text-sm underline" to="/cart">
            Quay lại sửa giỏ hàng
          </Link>
        </>
      )}
    </main>
  );
}
