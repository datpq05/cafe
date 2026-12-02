import { useState } from 'react';
import { useNavigate } from 'react-router';
import { Button, ConfirmDialog, EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { lineKey, useCart } from '../../stores/cart';
import { formatVnd } from '../../utils/money';
import { useCartPreview } from './queries';
import { isNotFound, isShownError } from './errors';

export function CartContents() {
  const { lines, subtotal } = useCartPreview();
  const { setQuantity, clear } = useCart();
  const [confirmClear, setConfirmClear] = useState(false);
  const navigate = useNavigate();
  const unavailable = lines.some(item => item.amount === null && !item.line.optionIds.length && !item.query.isPending);
  const optionsOnly = !unavailable && lines.some(item => item.line.optionIds.length > 0);
  if (!lines.length) return <EmptyState title="Giỏ hàng trống" description="Chọn món trong thực đơn để thêm vào giỏ." />;
  return <div className="grid gap-4">
    {lines.map(({ line, product, query, amount }) => {
      const key = lineKey(line);
      const variant = product?.variants.find(item => item.id === line.variantId);
      const missing = isNotFound(query.error);
      const hasOptions = line.optionIds.length > 0;
      return <article key={key} className="grid gap-2 rounded-[var(--radius-card)] bg-[var(--color-card)] border border-[var(--color-border)] p-4">
        <h3 className="font-semibold">{product?.name ?? `Món số ${line.productId}`} {variant && `· ${variant.name}`}</h3>
        {query.isPending ? <Skeleton title="Đang tải giá món" /> : isShownError(query.error) && !missing ?
          <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
          <p>{amount !== null ? formatVnd(amount) : hasOptions ? 'Giá tùy chọn chưa có, tổng cuối do quầy/hệ thống xác nhận.' : product?.status === 'SOLD_OUT' ? 'Hết món' : 'Món hoặc cỡ đã chọn không còn bán.'}</p>}
        {line.notes && <p>Ghi chú: {line.notes}</p>}
        <div className="flex items-center gap-2 flex-wrap">
          <Button aria-label="Giảm số lượng" disabled={line.quantity === 1} onClick={() => setQuantity(key, line.quantity - 1)}>−</Button>
          <span>{line.quantity}</span><Button aria-label="Tăng số lượng" disabled={amount === null && !hasOptions} onClick={() => setQuantity(key, line.quantity + 1)}>+</Button>
          <Button variant="ghost" onClick={() => setQuantity(key, 0)}>Bỏ món</Button>
        </div>
      </article>;
    })}
    <p className="font-semibold">Tạm tính: {subtotal === null ? 'Chưa xác định' : formatVnd(subtotal)}</p>
    {unavailable && <p role="alert">Có món hoặc cỡ không còn bán, hãy bỏ món đó trước khi tiếp tục.</p>}
    {optionsOnly && <p>Tạm tính chưa gồm tùy chọn, tổng cuối do quầy/hệ thống xác nhận.</p>}
    <p>Giá cuối cùng được xác nhận khi đặt đơn.</p>
    <Button variant="primary" disabled={unavailable} onClick={() => void navigate('/checkout')}>Tiếp tục đặt món</Button>
    <Button onClick={() => setConfirmClear(true)}>Xóa giỏ hàng</Button>
    <ConfirmDialog open={confirmClear} title="Xóa giỏ hàng?" description="Tất cả món đã chọn sẽ được bỏ khỏi giỏ."
      confirmLabel="Xóa giỏ hàng" cancelLabel="Giữ giỏ hàng" onConfirm={() => { clear(); setConfirmClear(false); }} onCancel={() => setConfirmClear(false)} />
  </div>;
}
