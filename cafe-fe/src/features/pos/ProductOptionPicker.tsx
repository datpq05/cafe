import { useState } from 'react';
import type { MenuProduct } from '../../types/menu';
import { formatVnd } from '../../utils/money';
import { validateSelection } from './options';

export interface ProductSelection {
  variantId: number;
  optionValueIds: number[];
  quantity: number;
  note: string;
  label: string;
}

export function ProductOptionPicker({ product, initial, onConfirm, onCancel, disabled = false }: {
  product: MenuProduct;
  initial?: Partial<ProductSelection>;
  onConfirm: (selection: ProductSelection) => void;
  onCancel: () => void;
  disabled?: boolean;
}) {
  const groups = product.optionGroups ?? [];
  const [variantId, setVariantId] = useState<number | null>(initial?.variantId ?? (product.variants.length === 1 ? product.variants[0].id : null));
  const [selected, setSelected] = useState(initial?.optionValueIds ?? groups.flatMap(g => g.values.filter(v => (v.default || v.isDefault) && v.available).map(v => v.id)));
  const [quantity, setQuantity] = useState(initial?.quantity ?? 1);
  const [note, setNote] = useState(initial?.note ?? '');
  const errors = validateSelection(groups, selected);
  return <div className="flex flex-col gap-5">
    <fieldset>
      <legend className="mb-2 text-sm font-bold">Chọn kích cỡ <span className="font-normal text-[var(--color-text-muted)]">· Bắt buộc</span></legend>
      <div className="grid grid-cols-2 gap-2 sm:grid-cols-3" aria-label="Chọn cỡ">
      {product.variants.map(v => <button type="button" key={v.id} disabled={disabled} aria-pressed={variantId === v.id}
        className={`flex min-h-[56px] flex-col items-center justify-center rounded-xl border px-3 py-2 text-sm transition-colors ${variantId === v.id ? 'border-[var(--color-accent)] bg-[var(--color-option-active)] text-[var(--color-accent)]' : 'border-[var(--color-border)] bg-[var(--color-card)] hover:bg-[var(--color-pill)]'}`}
        onClick={() => setVariantId(v.id)}><span className="font-bold">{v.name}</span><span>{formatVnd(v.price)}</span></button>)}
      </div>
    </fieldset>
    {groups.map(group => <fieldset key={group.id} className="min-w-0">
      <legend className="mb-2 text-sm font-bold">{group.name} <span className="font-normal text-[var(--color-text-muted)]">· {group.required ? 'Bắt buộc' : 'Tùy chọn'}{group.maxSelect > 1 ? ` · tối đa ${group.maxSelect}` : ''}</span></legend>
      <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
      {group.values.map(value => <label key={value.id} className={`flex min-h-[44px] cursor-pointer items-center gap-2 rounded-xl border px-3 py-2 text-sm transition-colors ${selected.includes(value.id) ? 'border-[var(--color-accent)] bg-[var(--color-option-active)] text-[var(--color-accent)]' : 'border-[var(--color-border)] bg-[var(--color-card)]'} ${!value.available || disabled ? 'cursor-not-allowed opacity-50' : 'hover:bg-[var(--color-pill)]'}`}>
        <input className="h-4 w-4 shrink-0 accent-[var(--color-accent)]" type={group.maxSelect === 1 ? 'radio' : 'checkbox'} name={`option-${group.id}`} checked={selected.includes(value.id)} disabled={!value.available || disabled}
          onChange={e => setSelected(current => group.maxSelect === 1
            ? [...current.filter(id => !group.values.some(v => v.id === id)), value.id]
            : e.target.checked ? [...current, value.id] : current.filter(id => id !== value.id))} />
        <span className="min-w-0">{value.name}{value.price > 0 ? ` · +${formatVnd(value.price)}` : ''}{!value.available ? ' · Tạm hết' : ''}</span>
      </label>)}
      </div>
      {errors[group.id] && <p role="alert">{errors[group.id]}</p>}
    </fieldset>)}
    <div className="flex items-center justify-between gap-3"><span className="text-sm font-bold">Số lượng món</span><div className="flex items-center gap-3">
      <button type="button" aria-label="Bớt số lượng" className="btn" style={{ minWidth: 44, minHeight: 44 }} disabled={quantity <= 1 || disabled} onClick={() => setQuantity(q => q - 1)}>−</button>
      <span>{quantity}</span>
      <button type="button" aria-label="Tăng số lượng" className="btn" style={{ minWidth: 44, minHeight: 44 }} disabled={quantity >= 999 || disabled} onClick={() => setQuantity(q => q + 1)}>+</button>
    </div></div>
    <label className="f">Ghi chú món<input className="in" maxLength={500} value={note} onChange={e => setNote(e.target.value)} /></label>
    <div className="sticky bottom-[-1rem] -mx-5 flex justify-end gap-2 border-t border-[var(--color-border-subtle)] bg-[var(--color-card)] px-5 pb-4 pt-3">
      <button type="button" className="btn" disabled={disabled} onClick={onCancel}>Hủy</button>
      <button type="button" className="btn p" disabled={disabled || variantId === null || Object.keys(errors).length > 0} onClick={() => {
        if (variantId === null) return;
        const label = groups.flatMap(g => g.values.filter(v => selected.includes(v.id)).map(v => `${g.name}: ${v.name}`)).join(', ');
        onConfirm({ variantId, optionValueIds: selected, quantity, note, label });
      }}>Thêm vào đơn</button>
    </div>
  </div>;
}
