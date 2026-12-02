import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { EmptyState, ErrorState, Modal, Skeleton, Toast } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { menuService } from '../../services/menu.service';
import { useCart } from '../../stores/cart';
import { useCustomerSession } from '../../stores/customerSession';
import type { CustomerOrderResponse } from '../../types/customer';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';
import { orderStatusLabel, paymentStatusLabel } from '../../utils/labels';

export function OrderHistoryPage() {
  const customerId = useCustomerSession(s => s.session?.customer.id);
  return <OrderHistoryContent key={customerId ?? 'guest'} />;
}

function OrderHistoryContent() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const add = useCart((s) => s.add);
  const { session, lastGuestToken, setLastGuestToken } = useCustomerSession();

  const [claimToken, setClaimToken] = useState(lastGuestToken ?? '');
  const [claimError, setClaimError] = useState('');
  const [claimOk, setClaimOk] = useState('');
  const [reorderInfo, setReorderInfo] = useState('');
  const [reviewOrder, setReviewOrder] = useState<CustomerOrderResponse | null>(null);
  const [reviewRating, setReviewRating] = useState(5);
  const [reviewComment, setReviewComment] = useState('');
  const [reviewError, setReviewError] = useState('');
  const [filter, setFilter] = useState<'ALL' | 'COMPLETED' | 'CANCELLED'>('ALL');
  const [detailId, setDetailId] = useState<number | null>(null);

  const ordersQuery = useQuery({
    queryKey: ['customer-orders', session?.customer.id],
    queryFn: ({ signal }) => customerService.myOrders(signal),
    enabled: Boolean(session),
  });
  const detailQuery = useQuery({
    queryKey: ['customer-order', session?.customer.id, detailId],
    queryFn: ({ signal }) => customerService.myOrder(detailId!, signal),
    enabled: Boolean(session) && detailId !== null,
  });

  if (!session) {
    return (
      <main className="ph">
        <div className="scr">
          <h1>Đơn hàng</h1>
          {lastGuestToken && (
            <section className="card sb">
              <div>
                <b>Đơn gần nhất của bạn</b>
                <br />
                <span className="mut sm">Mở lại để xem tiến độ hoặc thanh toán.</span>
              </div>
              <button type="button" className="btn s p" onClick={() => void navigate(`/orders/${lastGuestToken}`)}>
                Theo dõi đơn
              </button>
            </section>
          )}
          <EmptyState
            title="Đăng nhập để xem toàn bộ lịch sử"
            description="Bạn cũng có thể nhận lại đơn vừa đặt sau khi đăng nhập."
            actionLabel="Đăng nhập"
            onAction={() => void navigate('/login?redirect=/orders')}
          />
        </div>
      </main>
    );
  }

  async function handleClaim() {
    if (!claimToken.trim()) return;
    setClaimError('');
    setClaimOk('');
    try {
      await customerService.claimOrder(claimToken.trim());
      setClaimOk('Đã gắn đơn vào tài khoản của bạn.');
      if (claimToken.trim() === lastGuestToken) {
        setLastGuestToken(null);
      }
      setClaimToken('');
      await qc.invalidateQueries({ queryKey: ['customer-orders'] });
    } catch (err) {
      setClaimError(err instanceof Error ? err.message : 'Không nhận được đơn.');
    }
  }

  async function handleReorder(order: CustomerOrderResponse) {
    setReorderInfo('');
    const page = await menuService.products({ size: 100 });
    const missing: string[] = [];
    let addedCount = 0;

    for (const item of order.items) {
      const matchedProduct = page.items.find((p) => p.variants.some((v) => v.id === item.variantId));
      if (!matchedProduct || matchedProduct.status !== 'ACTIVE') {
        missing.push(`${item.productName} (${item.variantName})`);
        continue;
      }
      const optionIds = item.options
        .map((o) => o.optionValueId)
        .filter((id): id is number => typeof id === 'number');
      add({
        productId: matchedProduct.id,
        variantId: item.variantId,
        optionIds,
        quantity: item.quantity,
        notes: item.note ?? '',
      });
      addedCount++;
    }

    if (missing.length) {
      setReorderInfo(`Đã thêm ${addedCount} món vào giỏ. Món tạm hết không thêm được: ${missing.join(', ')}.`);
    } else if (addedCount > 0) {
      setReorderInfo(`Đã thêm lại ${addedCount} món vào giỏ hàng.`);
    }
  }

  async function handleSubmitReview() {
    if (!reviewOrder) return;
    const firstItem = reviewOrder.items[0];
    if (!firstItem) return;
    setReviewError('');
    try {
      const page = await menuService.products({ q: firstItem.productName, size: 10 });
      const product = page.items.find((p) => p.variants.some((v) => v.id === firstItem.variantId)) ?? page.items[0];
      if (!product) {
        setReviewError('Không tìm thấy sản phẩm để đánh giá.');
        return;
      }
      await customerService.createReview({
        orderId: reviewOrder.id,
        productId: product.id,
        rating: reviewRating,
        comment: reviewComment.trim() || undefined,
      });
      setReviewOrder(null);
      setReviewComment('');
      setClaimOk('Cảm ơn bạn đã gửi đánh giá!');
    } catch (err) {
      setReviewError(err instanceof Error ? err.message : 'Không gửi được đánh giá.');
    }
  }

  if (ordersQuery.isPending) {
    return (
      <main className="ph"><div className="scr">
        <Skeleton title="Đang tải lịch sử đơn hàng" />
      </div></main>
    );
  }

  if (ordersQuery.isError) {
    return (
      <main className="ph"><div className="scr">
        <ErrorState
          title="Không tải được đơn hàng"
          description={ordersQuery.error instanceof Error ? ordersQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void ordersQuery.refetch()}
        />
      </div></main>
    );
  }

  const visibleOrders = ordersQuery.data.filter((o) =>
    filter === 'ALL' ? true : filter === 'COMPLETED' ? o.status === 'COMPLETED' : o.status === 'CANCELLED',
  );

  return (
    <main className="ph">
      <div className="scr">
        <h1>Lịch sử đơn hàng</h1>

        <div className="seg" role="group" aria-label="Lọc đơn hàng" style={{ alignSelf: 'flex-start' }}>
          {([
            ['ALL', 'Tất cả'],
            ['COMPLETED', 'Hoàn thành'],
            ['CANCELLED', 'Đã hủy'],
          ] as const).map(([id, label]) => (
            <button key={id} type="button" aria-pressed={filter === id} onClick={() => setFilter(id)}>{label}</button>
          ))}
        </div>

        <section className="card col g6">
          <div className="row" style={{ alignItems: 'flex-end' }}>
            <label className="f grow">
              Nhận đơn đặt trước khi đăng nhập (guestToken)
              <input className="in" value={claimToken} onChange={(e) => setClaimToken(e.target.value)} />
            </label>
            <button type="button" className="btn s" onClick={() => void handleClaim()}>Nhận đơn</button>
          </div>
          {claimError && <p role="alert" className="bad sm">{claimError}</p>}
        </section>

        {claimOk && <Toast variant="success" message={claimOk} onClose={() => setClaimOk('')} />}
        {reorderInfo && (
          <div role="status" className="note col g6">
            <p>{reorderInfo}</p>
            <Link className="b7 acc" to="/cart">Mở giỏ hàng ngay</Link>
          </div>
        )}

        {!ordersQuery.data.length ? (
          <EmptyState
            title="Bạn chưa có đơn hàng nào"
            description="Hãy chọn món yêu thích để bắt đầu đơn đầu tiên."
            actionLabel="Xem thực đơn"
            onAction={() => void navigate('/menu')}
          />
        ) : !visibleOrders.length ? (
          <p className="mut">Không có đơn nào trong mục này.</p>
        ) : (
          visibleOrders.map((order) => (
            <article key={order.id} className="card col g6">
              <div className="sb">
                <b>Đơn {order.code}</b>
                <span className={`b ${order.status === 'COMPLETED' ? 'g' : order.status === 'CANCELLED' ? 'r' : 'y'}`}>{orderStatusLabel(order.status)}</span>
              </div>
              <span className="sm mut">{formatDateTime(order.createdAt)}</span>
              <ul className="col g4" style={{ listStyle: 'none', margin: 0, padding: 0 }}>
                {order.items.map((item) => (
                  <li key={item.id}>
                    {item.quantity} × {item.productName} ({item.variantName}) · {formatVnd(item.lineTotal)}
                  </li>
                ))}
              </ul>
              <div className="sb">
                <b className="num">{formatVnd(order.total)}</b>
                <div className="row">
                  {order.guestToken && <Link className="btn s" to={`/orders/${order.guestToken}`}>Theo dõi</Link>}
                  <button type="button" className="btn s" onClick={() => setDetailId(order.id)}>Chi tiết</button>
                  <button type="button" className="btn s" onClick={() => void handleReorder(order)}>Đặt lại</button>
                  {order.status === 'COMPLETED' && (
                    <button type="button" className="btn s" onClick={() => setReviewOrder(order)}>Đánh giá</button>
                  )}
                </div>
              </div>
            </article>
          ))
        )}
      </div>

      {detailId !== null && (
        <Modal open title="Chi tiết đơn hàng" onClose={() => setDetailId(null)}>
          {detailQuery.isPending ? <Skeleton title="Đang tải chi tiết đơn hàng" /> :
            detailQuery.isError ? <ErrorState title="Không tải được chi tiết đơn hàng" description={detailQuery.error.message} onRetry={() => void detailQuery.refetch()} /> :
            <div className="col g6">
              <b>Đơn {detailQuery.data.code}</b>
              <p>Trạng thái: {orderStatusLabel(detailQuery.data.status)}</p>
              <p>Thanh toán: {paymentStatusLabel(detailQuery.data.paymentStatus)}</p>
              {detailQuery.data.items.length ? <ul>{detailQuery.data.items.map((item) => (
                <li key={item.id}>{item.quantity} × {item.productName} ({item.variantName}) · {formatVnd(item.lineTotal)}</li>
              ))}</ul> : <p>Đơn hàng chưa có món.</p>}
              <p>Tạm tính: {formatVnd(detailQuery.data.subtotal)}</p>
              <p>Giảm giá: {formatVnd(detailQuery.data.discountAmount)}</p>
              {detailQuery.data.pointsDiscount != null && <p>Giảm bằng điểm: {formatVnd(detailQuery.data.pointsDiscount)}</p>}
              <b>Tổng cộng: {formatVnd(detailQuery.data.total)}</b>
            </div>}
        </Modal>
      )}
      {reviewOrder && (
        <Modal
          open
          title={`Đánh giá đơn ${reviewOrder.code}`}
          onClose={() => setReviewOrder(null)}
          footer={<button type="button" className="btn p" onClick={() => void handleSubmitReview()}>Gửi đánh giá</button>}
        >
          <div className="col">
            <label className="f">
              Số sao (1–5)
              <select className="in" value={reviewRating} onChange={(e) => setReviewRating(Number(e.target.value))}>
                {[5, 4, 3, 2, 1].map((n) => <option key={n} value={n}>{n} sao</option>)}
              </select>
            </label>
            <label className="f">
              Nhận xét
              <input className="in" value={reviewComment} onChange={(e) => setReviewComment(e.target.value)} />
            </label>
            {reviewError && <p role="alert" className="bad sm">{reviewError}</p>}
          </div>
        </Modal>
      )}
    </main>
  );
}
