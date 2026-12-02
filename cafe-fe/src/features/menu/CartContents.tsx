import { useState } from 'react';
import { useNavigate } from 'react-router';
import { ConfirmDialog, EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { lineKey, useCart } from '../../stores/cart';
import { formatVnd } from '../../utils/money';
import { useCartPreview } from './queries';
import { isNotFound, isShownError } from './errors';

export function CartContents() {
  const { lines, subtotal, quote, legacy } = useCartPreview();
  const { setQuantity, clear } = useCart();
  const [confirmClear, setConfirmClear] = useState(false);
  const navigate = useNavigate();
  const unavailable = lines.some(item => (item.query.isError || item.product?.status !== 'ACTIVE' || item.product?.availableForSale === false || !item.product?.variants.some(v => v.id === item.line.variantId)) && !item.query.isPending);
  const optionsOnly = legacy && !unavailable && lines.some(item => item.line.optionIds.length > 0);
  if (!lines.length) return <EmptyState title="Giỏ hàng trống" description="Chọn món trong thực đơn để thêm vào giỏ." />;
  return <div className="col">
    {lines.map(({ line, product, query, amount }) => {
      const key = lineKey(line);
      const variant = product?.variants.find(item => item.id === line.variantId);
      const missing = isNotFound(query.error);
      const hasOptions = line.optionIds.length > 0;
      return <article key={key} className="card col g6">
        <h3>{product?.name ?? `Món số ${line.productId}`} {variant && `· ${variant.name}`}</h3>
        {query.isPending ? <Skeleton title="Đang tải giá món" /> : isShownError(query.error) && !missing ?
          <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
          <p>{amount !== null ? formatVnd(amount) : !legacy && quote.calculating ? 'Đang tính giá…' : hasOptions ? 'Chờ báo giá tùy chọn từ hệ thống.' : product?.status === 'SOLD_OUT' ? 'Hết món' : 'Món hoặc cỡ đã chọn không còn bán.'}</p>}
        {!!line.optionLabels?.length && <p className="mut sm">{[variant?.name && `Size ${variant.name}`, ...line.optionLabels].filter(Boolean).join(', ')}</p>}
        {line.notes && <p>Ghi chú: {line.notes}</p>}
        <div className="row">
          <button type="button" className="back" aria-label="Giảm số lượng" disabled={line.quantity === 1} onClick={() => setQuantity(key, line.quantity - 1)}>−</button>
          <span className="num b7">{line.quantity}</span><button type="button" className="back" aria-label="Tăng số lượng" disabled={line.quantity >= 20 || unavailable} onClick={() => setQuantity(key, line.quantity + 1)}>+</button>
          <button type="button" className="btn s d" onClick={() => setQuantity(key, 0)}>Bỏ món</button>
        </div>
      </article>;
    })}
    <p className="b7 num">Tạm tính: {subtotal === null ? 'Chưa xác định' : formatVnd(subtotal)}</p>
    {quote.calculating && <p role="status">Đang tính tổng từ hệ thống…</p>}
    {!legacy && quote.error && <div role="alert">{quote.error.message} <button type="button" className="btn" onClick={() => void quote.refetch()}>Thử lại</button></div>}
    {unavailable && <p role="alert" className="note y">Có món hoặc cỡ không còn bán, hãy bỏ món đó trước khi tiếp tục.</p>}
    {optionsOnly && <p className="note">Tạm tính chưa gồm tùy chọn từ dữ liệu cũ; hệ thống sẽ báo giá lại khi xác nhận.</p>}
    <p className="mut sm">Giá cuối cùng được xác nhận khi đặt đơn.</p>
    <button type="button" className="btn a" disabled={unavailable || (!legacy && !quote.ready)} onClick={() => void navigate('/checkout')}>Tiếp tục đặt món</button>
    <button type="button" className="btn" onClick={() => setConfirmClear(true)}>Xóa giỏ hàng</button>
    <ConfirmDialog open={confirmClear} title="Xóa giỏ hàng?" description="Tất cả món đã chọn sẽ được bỏ khỏi giỏ."
      confirmLabel="Xóa giỏ hàng" cancelLabel="Giữ giỏ hàng" onConfirm={() => { clear(); setConfirmClear(false); }} onCancel={() => setConfirmClear(false)} />
  </div>;
}
