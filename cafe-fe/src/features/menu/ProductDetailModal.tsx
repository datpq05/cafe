import { useState } from 'react';
import { Modal } from '../../components/ui';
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
    footer={<div className="row" style={{ width: '100%', flexWrap: 'nowrap' }}>
      <button type="button" className="btn" aria-pressed={favorited} onClick={() => void handleToggleFavorite()}>
        {favorited ? 'Đã thích' : 'Yêu thích'}
      </button>
      <button type="button" className="btn a grow" disabled={amount === null || product.availableForSale === false} onClick={() => onAdd(line)}>
        {product.status === 'ACTIVE' && product.availableForSale === false ? 'Ngoài giờ bán' : amount === null ? (product.status === 'SOLD_OUT' ? 'Hết món' : 'Chưa mở bán') : `Thêm vào giỏ · ${formatVnd(amount)}`}
      </button>
    </div>}>
    <div className="col"><div className="h-40 rounded-[var(--radius-lg)] overflow-hidden"><ProductImage product={product} /></div>
      <fieldset className="col g6" style={{ border: 0, padding: 0, margin: 0 }}><legend className="b7 sm" style={{ marginBottom: 8 }}>Chọn cỡ</legend>
        {product.variants.map(variant => <button type="button" key={variant.id} className="opt"
          aria-pressed={variantId === variant.id} onClick={() => setVariant(variant.id)}>
          <span>{variant.name} · {formatVnd(variant.price)}</span></button>)}
      </fieldset>
      <label className="f">Ghi chú cho quán
        <input className="in" value={notes} onChange={event => setNotes(event.target.value)} />
      </label>
      <div className="sb"><span className="b7">Số lượng</span>
        <div className="row">
          <button type="button" className="back" aria-label="Giảm số lượng" disabled={quantity <= 1} onClick={() => setQuantity(quantity - 1)}>−</button>
          <span className="num b7">{quantity}</span>
          <button type="button" className="back" aria-label="Tăng số lượng" onClick={() => setQuantity(quantity + 1)}>+</button>
        </div>
      </div>
    </div>
  </Modal>;
}
