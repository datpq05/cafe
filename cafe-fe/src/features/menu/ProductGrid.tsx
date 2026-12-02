import { Coffee, Plus } from 'lucide-react';
import { Badge, Button } from '../../components/ui';
import { formatVnd } from '../../utils/money';
import type { MenuProduct } from '../../types/menu';

const badgeLabels: Record<string, string> = { BEST: 'Bán chạy', NEW: 'Món mới', POPULAR: 'Được yêu thích' };
export function ProductImage({ product }: { product: MenuProduct }) {
  return product.imageUrl ? <img src={product.imageUrl} alt="" loading="lazy" className="size-full object-cover" />
    : <span className="grid size-full place-items-center bg-[var(--color-pill)]"><Coffee aria-hidden="true" /></span>;
}
interface GridProps {
  products: MenuProduct[];
  onSelect: (id: number) => void;
  onQuickAdd: (product: MenuProduct) => void;
}
export function ProductGrid({ products, onSelect, onQuickAdd }: GridProps) {
  return <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-3 sm:gap-5">
    {products.map(product => {
      const variant = product.variants[0];
      const available = product.status === 'ACTIVE' && !!variant;
      return <article key={product.id} className="grid content-between gap-2 p-3 rounded-[var(--radius-card)] bg-[var(--color-card)] card-shadow">
        <button className="text-left" onClick={() => onSelect(product.id)}>
          <span className="block aspect-square overflow-hidden rounded-[var(--radius-lg)]"><ProductImage product={product} /></span>
          <span className="mt-2 block font-semibold">{product.name}</span>
        </button>
        {product.badge && badgeLabels[product.badge] && <Badge>{badgeLabels[product.badge]}</Badge>}
        {!available && <Badge variant="warning">{product.status === 'SOLD_OUT' ? 'Hết món' : 'Chưa mở bán'}</Badge>}
        <div className="flex flex-wrap items-center justify-between gap-1">
          <span className="font-bold">{variant && formatVnd(variant.price)}</span>
          <Button disabled={!available} aria-label={`Thêm ${product.name} vào giỏ`} onClick={() => onQuickAdd(product)}><Plus /></Button>
        </div>
      </article>;
    })}
  </div>;
}
