import { useState } from 'react';
import { Button, Input, Modal } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';
import type { CartLine, MenuProduct } from '../../types/menu';
import { formatVnd } from '../../utils/money';
import { estimateLine } from './estimate';
import { ProductImage } from './ProductGrid';

interface Props {
  product: MenuProduct;
  onClose: () => void;
  onAdd: (line: CartLine) => void;
  onRequireLogin?: () => void;
}
export function ProductDetailModal(props: Props) {
  return <ProductDetails key={props.product.id} {...props} />;
}
function ProductDetails({ product, onClose, onAdd, onRequireLogin }: Props) {
  const { session, setPendingFavorite } = useCustomerSession();

  const [variantId, setVariant] = useState(product.variants[0]?.id);
  const [quantity, setQuantity] = useState(1);
  const [notes, setNotes] = useState('');
  const [favorited, setFavorited] = useState(false);

  const line = { productId: product.id, variantId, quantity, optionIds: [], notes: notes.trim() };
  const amount = estimateLine(line, product);

  async function handleToggleFavorite() {
    if (!session) {
      setPendingFavorite(product.id);
      onClose();
      onRequireLogin?.();
      return;
    }
    if (favorited) {
      await customerService.removeFavorite(product.id);
      setFavorited(false);
    } else {
      await customerService.addFavorite(product.id);
      setFavorited(true);
    }
  }

  return <Modal open title={product.name} description={product.description ?? undefined} onClose={onClose}
    footer={<div className="flex flex-wrap gap-2">
      <Button variant="secondary" onClick={() => void handleToggleFavorite()}>
        {favorited ? 'Đã thích' : 'Yêu thích'}
      </Button>
      <Button variant="primary" disabled={amount === null} onClick={() => onAdd(line)}>
        {amount === null ? (product.status === 'SOLD_OUT' ? 'Hết món' : 'Chưa mở bán') : `Thêm vào giỏ · ${formatVnd(amount)}`}
      </Button>
    </div>}>
    <div className="grid gap-4"><div className="h-40 rounded-[var(--radius-md)] overflow-hidden"><ProductImage product={product} /></div>
      <fieldset><legend className="mb-2 font-semibold">Chọn cỡ</legend><div className="flex flex-wrap gap-2">
        {product.variants.map(variant => <Button key={variant.id} variant={variantId === variant.id ? 'primary' : 'secondary'}
          aria-pressed={variantId === variant.id} onClick={() => setVariant(variant.id)}>{variant.name} · {formatVnd(variant.price)}</Button>)}
      </div></fieldset>
      <Input label="Ghi chú cho quán" value={notes} onChange={event => setNotes(event.target.value)} />
      <div className="flex items-center gap-3"><span>Số lượng</span>
        <Button aria-label="Giảm số lượng" disabled={quantity <= 1} onClick={() => setQuantity(quantity - 1)}>−</Button>
        <span>{quantity}</span><Button aria-label="Tăng số lượng" onClick={() => setQuantity(quantity + 1)}>+</Button>
      </div>
    </div>
  </Modal>;
}
