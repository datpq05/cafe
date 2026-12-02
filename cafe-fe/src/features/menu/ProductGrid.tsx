import { Coffee, Plus } from 'lucide-react';
import { formatVnd } from '../../utils/money';
import type { MenuProduct } from '../../types/menu';
import { imageUrl } from '../../utils/image';

const badgeLabels: Record<string, string> = { BEST: 'Bán chạy', NEW: 'Món mới', POPULAR: 'Được yêu thích' };
export function ProductImage({ product, width = 320, height = 240 }: { product: MenuProduct; width?: number; height?: number }) {
  return product.imageUrl ? <img src={imageUrl(product.imageUrl, { w: width, h: height }) ?? undefined} alt={product.name} loading="lazy" className="size-full object-cover" />
    : <span className="grid size-full place-items-center bg-[var(--color-pill)]"><Coffee aria-hidden="true" /></span>;
}
interface GridProps {
  products: MenuProduct[];
  onSelect: (id: number) => void;
  onQuickAdd: (product: MenuProduct) => void;
}
export function ProductGrid({ products, onSelect, onQuickAdd }: GridProps) {
  return <div style={{ display: 'grid', gridTemplateColumns: 'repeat(2, minmax(0, 1fr))', gap: 12 }}>
    {products.map(product => {
      const variant = product.variants[0];
      const available = product.status === 'ACTIVE' && product.availableForSale !== false && !!variant;
      return <article key={product.id} className="card col g6" style={{ padding: 10, justifyContent: 'space-between' }}>
        <button type="button" className="col g6" style={{ textAlign: 'left', background: 'transparent', border: 0, padding: 0 }} onClick={() => onSelect(product.id)}>
          <span className="block aspect-square overflow-hidden rounded-[var(--radius-lg)]"><ProductImage product={product} /></span>
          <b>{product.name}</b>
        </button>
        <div className="row g6">
          {product.badge && badgeLabels[product.badge] && <span className="b g">{badgeLabels[product.badge]}</span>}
          {!available && <span className="b y">{product.status === 'SOLD_OUT' ? 'Hết món' : product.status === 'ACTIVE' && product.availableForSale === false ? 'Ngoài giờ bán' : 'Chưa mở bán'}</span>}
        </div>
        <div className="sb">
          <span className="num b7">{variant && formatVnd(variant.price)}</span>
          <button type="button" className="back" disabled={!available} aria-label={`Thêm ${product.name} vào giỏ`} onClick={() => product.optionGroups?.length ? onSelect(product.id) : onQuickAdd(product)}><Plus aria-hidden="true" /></button>
        </div>
      </article>;
    })}
  </div>;
}
