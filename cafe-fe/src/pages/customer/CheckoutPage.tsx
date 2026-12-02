import { useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { EmptyState, Skeleton, Toast } from '../../components/ui';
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
      <main className="ph">
        <div className="scr">
          <h1>Xác nhận & Thanh toán đơn {createdOrder.code}</h1>
          <section className="card col g6">
            <div className="sb">
              <span>Hình thức</span>
              <span className="b g">{createdOrder.channel === 'DINE_IN' ? `Tại bàn ${createdOrder.tableCode ?? ''}` : 'Mang đi'}</span>
            </div>
            <div className="sb sm">
              <span className="mut">Tạm tính</span>
              <span className="num">{formatVnd(createdOrder.subtotal)}</span>
            </div>
            <div className="sb sm">
              <span className="mut">Giảm giá</span>
              <span className="num">-{formatVnd(createdOrder.discountAmount)}</span>
            </div>
            <hr className="hr" />
            <div className="sb b7">
              <span>Tổng cần trả</span>
              <span className="num" style={{ fontSize: 20 }}>{formatVnd(createdOrder.total)}</span>
            </div>
          </section>

          <section className="card col">
            <h2>Ưu đãi & điểm thưởng</h2>
            <div className="row" style={{ alignItems: 'flex-end', flexWrap: 'nowrap' }}>
              <label className="f grow">Mã khuyến mãi
                <input className="in" value={promoCode} onChange={(e) => setPromoCode(e.target.value)} placeholder="VD: GIAM10" />
              </label>
              <button type="button" className="btn" disabled={applyingDiscount || !promoCode.trim()} onClick={() => void handleApplyPromo()}>
                Áp mã
              </button>
              {createdOrder.discountAmount > 0 && (
                <button type="button" className="btn" disabled={applyingDiscount} onClick={() => void handleRemovePromo()}>
                  Gỡ mã
                </button>
              )}
            </div>
            {session && (
              <>
                <div className="row" style={{ alignItems: 'flex-end', flexWrap: 'nowrap' }}>
                  <label className="f grow">Đổi điểm
                    <input className="in" type="number" value={pointsInput} onChange={(e) => setPointsInput(e.target.value)} placeholder="Số điểm" />
                  </label>
                  <button type="button" className="btn" disabled={applyingDiscount} onClick={() => void handleRedeemPoints()}>
                    Đổi điểm
                  </button>
                </div>
                <div className="row" style={{ alignItems: 'flex-end', flexWrap: 'nowrap' }}>
                  <label className="f grow">Mã phiếu quà (UUID)
                    <input className="in" value={voucherCode} onChange={(e) => setVoucherCode(e.target.value)} />
                  </label>
                  <button type="button" className="btn" disabled={applyingDiscount || !voucherCode.trim()} onClick={() => void handleApplyVoucher()}>
                    Dùng phiếu
                  </button>
                </div>
              </>
            )}
            {discountError && <p role="alert" className="bad sm">{discountError}</p>}
            {discountNotice && <Toast variant="success" message={discountNotice} onClose={() => setDiscountNotice('')} />}
          </section>
        </div>
        <div className="ft">
          <div className="sb">
            <span className="mut">Chọn phương thức thanh toán</span>
            <b className="num" style={{ fontSize: 20 }}>{formatVnd(createdOrder.total)}</b>
          </div>
          <button type="button" className="btn a" onClick={() => void navigate(`/pay/${createdOrder.guestToken}`)}>
            Thanh toán MoMo / VNPAY · {formatVnd(createdOrder.total)}
          </button>
          {createdOrder.channel === 'DINE_IN' && (
            <button type="button" className="btn" onClick={() => void navigate(`/orders/${createdOrder.guestToken}`)}>
              Trả tại quầy sau (theo dõi đơn ngay)
            </button>
          )}
        </div>
      </main>
    );
  }

  const hasCart = cartItems.length > 0;
  return (
    <main className="ph">
      <div className="scr">
        <div className="row">
          <Link className="back" to="/cart" aria-label="Quay lại">←</Link>
          <h1>Đặt món</h1>
        </div>
        {qrTable && (
          <>
            <div className="seg" style={{ alignSelf: 'flex-start' }}>
              <button type="button" aria-pressed={channel === 'DINE_IN'} onClick={() => setChannel('DINE_IN')}>Tại chỗ</button>
              <button type="button" aria-pressed={channel === 'TAKEAWAY'} onClick={() => setChannel('TAKEAWAY')}>Mang đi</button>
              <button type="button" onClick={() => { setQrTable(null); setChannel('TAKEAWAY'); }}>Bỏ bàn</button>
            </div>
            <div className="note">
              <b>Đang gắn bàn QR.</b> Bàn {qrTable.code} · {qrTable.area}
            </div>
          </>
        )}

        {!hasCart ? (
          <EmptyState
            title="Giỏ hàng đang trống"
            description="Hãy chọn món trong thực đơn trước khi đặt đơn."
            actionLabel="Xem thực đơn"
            onAction={() => void navigate('/menu')}
          />
        ) : (
          <>
            <label className="f">Tên khách hàng
              <input className="in" value={guestName} onChange={(e) => setGuestName(e.target.value)} />
            </label>
            <label className="f">Số điện thoại
              <input className="in" value={guestPhone} onChange={(e) => setGuestPhone(e.target.value)} />
            </label>
            <label className="f">Ghi chú đơn hàng
              <input className="in" value={note} onChange={(e) => setNote(e.target.value)} />
            </label>

            <section className="card col">
              <h2>Món đã chọn</h2>
              {pendingQueries && <Skeleton title="Đang kiểm tra giá món mới nhất" />}
              {lines.map(({ line, product, amount }) => {
                const variant = product?.variants.find((v) => v.id === line.variantId);
                return (
                  <div key={`${line.productId}-${line.variantId}-${line.notes}`} className="sb">
                    <span>
                      {line.quantity} × {product?.name ?? `Món #${line.productId}`} {variant ? `(${variant.name})` : ''}
                    </span>
                    <span className="num">{amount !== null ? formatVnd(amount) : 'Chờ xác nhận'}</span>
                  </div>
                );
              })}
            </section>

            {priceChangedMsg && (
              <div role="alert" className="note y">
                <b>{priceChangedMsg}</b>
              </div>
            )}
            {errorMsg && (
              <p role="alert" className="bad b7">
                {errorMsg}
              </p>
            )}
            <Link className="acc b7" style={{ textAlign: 'center' }} to="/cart">
              Quay lại sửa giỏ hàng
            </Link>
          </>
        )}
      </div>
      <div className="ft">
        {hasCart && (
          <div className="sb">
            <span className="mut">Tạm tính</span>
            <b className="num" style={{ fontSize: 20 }}>{subtotal !== null ? formatVnd(subtotal) : 'Chưa xác định'}</b>
          </div>
        )}
        <button type="button" className="btn a" disabled={!hasCart || unavailable || submitting} onClick={() => void handleCreateOrder()}>
          {submitting ? 'Đang tạo đơn...' : priceChangedMsg ? 'Xác nhận đặt theo giá mới' : 'Xác nhận đặt món'}
        </button>
      </div>
    </main>
  );
}
