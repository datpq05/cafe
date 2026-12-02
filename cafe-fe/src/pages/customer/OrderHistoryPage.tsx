import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { Badge, Button, Card, EmptyState, ErrorState, Input, Modal, Skeleton, Toast } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { menuService } from '../../services/menu.service';
import { useCart } from '../../stores/cart';
import { useCustomerSession } from '../../stores/customerSession';
import type { CustomerOrderResponse } from '../../types/customer';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';

export function OrderHistoryPage() {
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

  const ordersQuery = useQuery({
    queryKey: ['customer-orders'],
    queryFn: ({ signal }) => customerService.myOrders(signal),
    enabled: Boolean(session),
  });

  if (!session) {
    return (
      <main className="mx-auto grid max-w-lg gap-4 p-4">
        <h1 className="font-serif text-2xl font-bold">Đơn hàng</h1>
        {lastGuestToken && (
          <Card>
            <div className="flex items-center justify-between gap-2">
              <div>
                <p className="font-semibold">Đơn gần nhất của bạn</p>
                <p className="text-xs text-[var(--color-muted)]">Mở lại để xem tiến độ hoặc thanh toán.</p>
              </div>
              <Button variant="primary" size="sm" onClick={() => void navigate(`/orders/${lastGuestToken}`)}>
                Theo dõi đơn
              </Button>
            </div>
          </Card>
        )}
        <EmptyState
          title="Đăng nhập để xem toàn bộ lịch sử"
          description="Bạn cũng có thể nhận lại đơn vừa đặt sau khi đăng nhập."
          actionLabel="Đăng nhập"
          onAction={() => void navigate('/login?redirect=/orders')}
        />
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
      <main className="mx-auto max-w-lg p-4">
        <Skeleton title="Đang tải lịch sử đơn hàng" />
      </main>
    );
  }

  if (ordersQuery.isError) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <ErrorState
          title="Không tải được đơn hàng"
          description={ordersQuery.error instanceof Error ? ordersQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void ordersQuery.refetch()}
        />
      </main>
    );
  }

  return (
    <main className="mx-auto grid max-w-lg gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Lịch sử đơn hàng</h1>

      <Card>
        <div className="grid gap-2">
          <div className="flex gap-2 items-end">
            <div className="flex-1">
              <Input label="Nhận đơn đặt trước khi đăng nhập (guestToken)" value={claimToken} onChange={(e) => setClaimToken(e.target.value)} />
            </div>
            <Button size="sm" onClick={() => void handleClaim()}>Nhận đơn</Button>
          </div>
          {claimError && <p role="alert" className="text-xs text-[var(--color-danger)]">{claimError}</p>}
        </div>
      </Card>

      {claimOk && <Toast variant="success" message={claimOk} onClose={() => setClaimOk('')} />}
      {reorderInfo && (
        <div role="status" className="grid gap-2 rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-3 text-sm">
          <p>{reorderInfo}</p>
          <Link className="font-semibold underline" to="/cart">Mở giỏ hàng ngay</Link>
        </div>
      )}

      {!ordersQuery.data.length ? (
        <EmptyState
          title="Bạn chưa có đơn hàng nào"
          description="Hãy chọn món yêu thích để bắt đầu đơn đầu tiên."
          actionLabel="Xem thực đơn"
          onAction={() => void navigate('/menu')}
        />
      ) : (
        <div className="grid gap-3">
          {ordersQuery.data.map((order) => (
            <Card key={order.id}>
              <div className="grid gap-2 text-sm">
                <div className="flex items-center justify-between">
                  <span className="font-bold">Đơn {order.code}</span>
                  <Badge variant={order.status === 'COMPLETED' ? 'success' : 'info'}>{order.status}</Badge>
                </div>
                <p className="text-xs text-[var(--color-muted)]">{formatDateTime(order.createdAt)}</p>
                <ul className="grid gap-1">
                  {order.items.map((item) => (
                    <li key={item.id}>
                      {item.quantity} × {item.productName} ({item.variantName}) · {formatVnd(item.lineTotal)}
                    </li>
                  ))}
                </ul>
                <div className="flex items-center justify-between border-t border-[var(--color-border)] pt-2">
                  <span className="font-bold">{formatVnd(order.total)}</span>
                  <div className="flex gap-2">
                    <Button size="sm" variant="secondary" onClick={() => void handleReorder(order)}>
                      Đặt lại
                    </Button>
                    {order.status === 'COMPLETED' && (
                      <Button size="sm" variant="ghost" onClick={() => setReviewOrder(order)}>
                        Đánh giá
                      </Button>
                    )}
                  </div>
                </div>
              </div>
            </Card>
          ))}
        </div>
      )}

      {reviewOrder && (
        <Modal
          open
          title={`Đánh giá đơn ${reviewOrder.code}`}
          onClose={() => setReviewOrder(null)}
          footer={<Button variant="primary" onClick={() => void handleSubmitReview()}>Gửi đánh giá</Button>}
        >
          <div className="grid gap-3">
            <label className="grid gap-1 text-sm font-medium">
              Số sao (1–5)
              <select
                className="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-2"
                value={reviewRating}
                onChange={(e) => setReviewRating(Number(e.target.value))}
              >
                {[5, 4, 3, 2, 1].map((n) => <option key={n} value={n}>{n} sao</option>)}
              </select>
            </label>
            <Input label="Nhận xét" value={reviewComment} onChange={(e) => setReviewComment(e.target.value)} />
            {reviewError && <p role="alert" className="text-xs text-[var(--color-danger)]">{reviewError}</p>}
          </div>
        </Modal>
      )}
    </main>
  );
}
