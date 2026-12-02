import { useRef, useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { EmptyState, Skeleton, Toast } from '../../components/ui';
import { useCartPreview } from '../../features/menu/queries';
import { ApiRequestError } from '../../services/http';
import { publicOrderService } from '../../services/publicOrder.service';
import { lineKey, useCart } from '../../stores/cart';
import { useCustomerSession } from '../../stores/customerSession';
import type { OrderChannel, PublicOrderResponse } from '../../types/customer';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';
import { quoteItems } from '../../features/menu/quote';
import { formatDateTime } from '../../utils/datetime';

export function CheckoutPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const createOrder = useMutation({ mutationFn: ({ payload, key }: {
    payload: Parameters<typeof publicOrderService.createOrder>[0]; key: string;
  }) => publicOrderService.createOrder(payload, key) });
  const { cartItems, clear } = useCart();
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
  const [pickupAt, setPickupAt] = useState('');
  const [cupName, setCupName] = useState('');
  const points = session && pointsInput ? Number(pointsInput) : undefined;
  const invalidPoints = points !== undefined && (!Number.isSafeInteger(points) || points <= 0);
  const { lines, subtotal, quote, legacy } = useCartPreview(channel, promoCode.trim() || undefined, invalidPoints ? undefined : points);
  const [voucherCode, setVoucherCode] = useState('');
  const [discountError, setDiscountError] = useState('');
  const [discountNotice, setDiscountNotice] = useState('');
  const [applyingDiscount, setApplyingDiscount] = useState(false);

  const createKeyRef = useRef<string>(createIdempotencyKey());
  const lastPayload = useRef('');
  const missingGuestPhone = !session && !guestPhone.trim();
  const pendingQueries = lines.some((l) => l.query.isPending);
  const unavailable = lines.some(l => !l.query.isPending && (l.query.isError || l.product?.status !== 'ACTIVE' || l.product?.availableForSale === false || !l.product?.variants.some(v => v.id === l.line.variantId)));

  async function handleCreateOrder() {
    if (!cartItems.length || unavailable || invalidPoints || (!legacy && !quote.ready)) return;
    if (missingGuestPhone) {
      setErrorMsg('Vui lòng nhập số điện thoại để đặt món.');
      return;
    }
    setSubmitting(true);
    setErrorMsg('');
    setPriceChangedMsg('');
    try {
      const effectiveChannel: OrderChannel = channel === 'DINE_IN' && qrTable ? 'DINE_IN' : 'TAKEAWAY';
      const payload = {
        channel: effectiveChannel,
        qrToken: effectiveChannel === 'DINE_IN' ? qrTable?.qrToken : undefined,
        guestName: guestName.trim() || undefined,
        guestPhone: guestPhone.trim() || undefined,
        note: note.trim() || undefined,
        expectedTotal: subtotal ?? undefined,
        promotionCode: promoCode.trim() || undefined,
        points,
        pickupAt: effectiveChannel === 'TAKEAWAY' && pickupAt ? `${pickupAt}:00+07:00` : undefined,
        cupName: effectiveChannel === 'TAKEAWAY' ? cupName.trim() || undefined : undefined,
        items: quoteItems(cartItems),
      };
      const fingerprint = JSON.stringify(payload);
      if (lastPayload.current && lastPayload.current !== fingerprint) createKeyRef.current = createIdempotencyKey();
      lastPayload.current = fingerprint;
      const order = await createOrder.mutateAsync({ payload, key: createKeyRef.current });
      setLastGuestToken(order.guestToken);
      setCreatedOrder(order);
      clear();
      void queryClient.invalidateQueries({ queryKey: ['public-quote'] });
      void queryClient.invalidateQueries({ queryKey: ['customer'] });
    } catch (err) {
      if (err instanceof ApiRequestError && err.code === 'PRICE_CHANGED') {
        setPriceChangedMsg(err.message || 'Giá món đã thay đổi trên hệ thống. Vui lòng kiểm tra lại và xác nhận đặt lại.');
        createKeyRef.current = createIdempotencyKey();
        await Promise.all(lines.map((l) => l.query.refetch()));
        await quote.refetch();
      } else {
        setErrorMsg(err instanceof Error ? err.message : 'Không thể tạo đơn hàng.');
      }
    } finally {
      setSubmitting(false);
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
            <p className="mut">Mã ưu đãi và điểm đã được xác nhận khi đặt đơn.</p>
            {session && (
              <>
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
            <label className="f">{session ? 'Số điện thoại' : 'Số điện thoại *'}
              <input
                className="in"
                type="tel"
                required={!session}
                value={guestPhone}
                onChange={(e) => setGuestPhone(e.target.value)}
                placeholder={!session ? 'Nhập số điện thoại để theo dõi & tích điểm' : undefined}
              />
              {!session && (
                <small className="mut">
                  Đơn hàng sẽ tự động đồng bộ khi bạn đăng nhập hoặc đăng ký bằng số điện thoại này.
                </small>
              )}
            </label>
            <label className="f">Ghi chú đơn hàng
              <input className="in" value={note} onChange={(e) => setNote(e.target.value)} />
            </label>
            {channel === 'TAKEAWAY' && <>
              <label className="f">Giờ lấy món (giờ Việt Nam)
                <input className="in" type="datetime-local" value={pickupAt} onChange={e => setPickupAt(e.target.value)} />
              </label>
              <p className="mut sm">{pickupAt ? `Hẹn lấy: ${formatDateTime(`${pickupAt}:00+07:00`)}` : 'Để trống để lấy sớm nhất.'}</p>
              <label className="f">Tên ghi trên ly
                <input className="in" maxLength={100} value={cupName} onChange={e => setCupName(e.target.value)} />
              </label>
            </>}
            <section className="card col">
              <h2>Ưu đãi & điểm thưởng</h2>
              <label className="f">Mã ưu đãi
                <input className="in" maxLength={100} value={promoCode} onChange={e => setPromoCode(e.target.value)} placeholder="Nhập mã khuyến mãi" />
              </label>
              {session && <label className="f">Dùng X điểm
                <input className="in" type="number" min={1} step={1} value={pointsInput} onChange={e => setPointsInput(e.target.value)} placeholder="Số điểm muốn dùng" />
              </label>}
              {invalidPoints && <p role="alert">Số điểm muốn dùng phải là số nguyên dương.</p>}
              {quote.calculating && <p role="status">Đang tính tổng từ hệ thống…</p>}
              {quote.error && !legacy && <p role="alert">{quote.error.message} <button type="button" className="btn" onClick={() => void quote.refetch()}>Thử lại</button></p>}
              {quote.ready && <>
                <div className="sb"><span>Tạm tính món</span><span>{formatVnd(quote.data!.subtotal)}</span></div>
                <div className="sb"><span>Giảm mã ưu đãi</span><span>{formatVnd(quote.data!.promotionDiscount)}</span></div>
                <div className="sb"><span>Giảm từ điểm</span><span>{formatVnd(quote.data!.pointsDiscount)}</span></div>
              </>}
            </section>

            <section className="card col">
              <h2>Món đã chọn</h2>
              {pendingQueries && <Skeleton title="Đang kiểm tra giá món mới nhất" />}
              {lines.map(({ line, product, amount }) => {
                const variant = product?.variants.find((v) => v.id === line.variantId);
                return (
                  <div key={lineKey(line)} className="sb">
                    <span>
                      {line.quantity} × {product?.name ?? `Món #${line.productId}`} {variant ? `(${variant.name})` : ''}
                      {!!line.optionLabels?.length && <small className="mut block">{line.optionLabels.join(', ')}</small>}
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
        <button type="button" className="btn a" disabled={!hasCart || unavailable || invalidPoints || (!legacy && !quote.ready) || submitting} onClick={() => void handleCreateOrder()}>
          {submitting ? 'Đang tạo đơn...' : priceChangedMsg ? 'Xác nhận đặt theo giá mới' : 'Xác nhận đặt món'}
        </button>
      </div>
    </main>
  );
}
