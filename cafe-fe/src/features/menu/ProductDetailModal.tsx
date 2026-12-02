import { useState } from 'react';
import { Modal } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';
import type { CartLine, MenuProduct } from '../../types/menu';
import { formatVnd } from '../../utils/money';
import { estimateLine } from './estimate';
import { ProductImage } from './ProductGrid';
import { optionsValid, quoteItems, useQuote } from './quote';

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
  const [optionIds, setOptions] = useState<number[]>([]);
  const [favoriteError, setFavoriteError] = useState('');

  const line = { productId: product.id, variantId: variantId!, quantity, optionIds, notes: notes.trim(),
    ...(product.optionGroups ? { optionLabels: product.optionGroups.flatMap(group => group.values.filter(value => optionIds.includes(value.id)).map(value => value.name)) } : {}) };
  const amount = product.optionGroups === undefined ? estimateLine(line, product) : null;

  async function handleToggleFavorite() {
    if (!session) {
      setPendingFavorite(product.id);
      onClose();
      onRequireLogin?.();
      return;
    }
    try {
      setFavoriteError('');
      if (favorited) {
        await customerService.removeFavorite(product.id);
        setFavorited(false);
      } else {
        await customerService.addFavorite(product.id);
        setFavorited(true);
      }
    } catch (error) {
      setFavoriteError(error instanceof Error ? error.message : 'Không thể cập nhật món yêu thích.');
    }
  }

  return <Modal open title={product.name} description={product.description ?? undefined} onClose={onClose}
    footer={<div className="row" style={{ width: '100%', flexWrap: 'nowrap' }}>
      <button type="button" className="btn" aria-pressed={favorited} onClick={() => void handleToggleFavorite()}>
        {favorited ? 'Đã thích' : 'Yêu thích'}
      </button>
      {product.optionGroups ? <QuoteAdd product={product} line={line} onAdd={onAdd} /> : <button type="button" className="btn a grow" disabled={amount === null || product.availableForSale === false} onClick={() => onAdd(line)}>
        {product.status === 'ACTIVE' && product.availableForSale === false ? 'Ngoài giờ bán' : amount === null ? (product.status === 'SOLD_OUT' ? 'Hết món' : 'Chưa mở bán') : `Thêm vào giỏ · ${formatVnd(amount)}`}
      </button>}
    </div>}>
    <div className="col"><div className="aspect-[4/3] w-full max-h-72 rounded-[var(--radius-lg)] overflow-hidden bg-[var(--color-pill)]"><ProductImage product={product} width={800} height={600} fit="contain" /></div>
      <fieldset className="col g6" style={{ border: 0, padding: 0, margin: 0 }}><legend className="b7 sm" style={{ marginBottom: 8 }}>Chọn cỡ</legend>
        {product.variants.map(variant => <button type="button" key={variant.id} className="opt"
          aria-pressed={variantId === variant.id} onClick={() => setVariant(variant.id)}>
          <span>{variant.name} · {formatVnd(variant.price)}</span></button>)}
      </fieldset>
      {(product.optionGroups ?? []).map(group => <fieldset key={group.id} className="col g6" style={{ border: 0, padding: 0 }}>
        <legend className="b7">{group.name} · {group.required || group.minSelect > 0 ? 'Bắt buộc' : 'Tùy chọn'} · Chọn {group.minSelect}–{group.maxSelect}</legend>
        {group.values.length === 0 && <p className="mut">Chưa có tùy chọn.</p>}
        {group.values.map(value => {
          const selected = optionIds.includes(value.id);
          const full = group.values.filter(item => optionIds.includes(item.id)).length >= group.maxSelect;
          return <button type="button" key={value.id} className="opt" style={{ minHeight: 44 }} aria-pressed={selected}
            disabled={!value.available || (!selected && full && group.maxSelect !== 1)}
            onClick={() => setOptions(ids => selected ? ids.filter(id => id !== value.id)
              : [...(group.maxSelect === 1 ? ids.filter(id => !group.values.some(item => item.id === id)) : ids), value.id])}>
            <span>{value.name} · +{formatVnd(value.price)}{!value.available && ' · Hết hàng'}</span>
          </button>;
        })}
      </fieldset>)}
      {favoriteError && <p role="alert">{favoriteError}</p>}
      <label className="f">Ghi chú cho quán
        <input className="in" value={notes} onChange={event => setNotes(event.target.value)} />
      </label>
      <div className="sb"><span className="b7">Số lượng</span>
        <div className="row">
          <button type="button" className="back" aria-label="Giảm số lượng" disabled={quantity <= 1} onClick={() => setQuantity(quantity - 1)}>−</button>
          <span className="num b7">{quantity}</span>
          <button type="button" className="back" aria-label="Tăng số lượng" disabled={quantity >= 20} onClick={() => setQuantity(quantity + 1)}>+</button>
        </div>
      </div>
    </div>
  </Modal>;
}

function QuoteAdd({ product, line, onAdd }: { product: MenuProduct; line: CartLine; onAdd: Props['onAdd'] }) {
  const qrTable = useCustomerSession(state => state.qrTable);
  const valid = optionsValid(product, line.optionIds) && !!line.variantId && product.status === 'ACTIVE' && product.availableForSale !== false;
  const quote = useQuote({ channel: qrTable ? 'DINE_IN' : 'TAKEAWAY', items: quoteItems([line]) }, valid);
  return <div className="col grow" aria-live="polite">
    {!optionsValid(product, line.optionIds) && <p className="note">Vui lòng chọn đủ các nhóm bắt buộc.</p>}
    {quote.error && <p role="alert">{quote.error.message}</p>}
    <button type="button" className="btn a" style={{ minHeight: 44 }} disabled={!valid || !quote.ready} onClick={() => onAdd(line)}>
      {!valid ? 'Chưa đủ tùy chọn hoặc món ngừng bán' : quote.calculating ? 'Đang tính giá…' : quote.ready ? `Thêm vào giỏ · ${formatVnd(quote.data!.total)}` : 'Chưa thể tính giá'}
    </button>
    {quote.error && <button type="button" className="btn" onClick={() => void quote.refetch()}>Thử tính lại</button>}
  </div>;
}
