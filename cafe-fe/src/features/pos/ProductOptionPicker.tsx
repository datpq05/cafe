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
  return <div className="col">
    <div className="seg" aria-label="Chọn cỡ">
      {product.variants.map(v => <button type="button" key={v.id} aria-pressed={variantId === v.id} onClick={() => setVariantId(v.id)}>{v.name} · {formatVnd(v.price)}</button>)}
    </div>
    {groups.map(group => <fieldset key={group.id}>
      <legend>{group.name} {group.required ? '(Bắt buộc)' : '(Tùy chọn)'} · chọn {group.minSelect}–{group.maxSelect}</legend>
      {group.values.map(value => <label className="opt" key={value.id} style={{ minHeight: 44 }}>
        <input type={group.maxSelect === 1 ? 'radio' : 'checkbox'} name={`option-${group.id}`} checked={selected.includes(value.id)} disabled={!value.available || disabled}
          onChange={e => setSelected(current => group.maxSelect === 1
            ? [...current.filter(id => !group.values.some(v => v.id === id)), value.id]
            : e.target.checked ? [...current, value.id] : current.filter(id => id !== value.id))} />
        {value.name}{value.price > 0 ? ` · +${formatVnd(value.price)}` : ''}{!value.available ? ' · Tạm hết' : ''}
      </label>)}
      {errors[group.id] && <p role="alert">{errors[group.id]}</p>}
    </fieldset>)}
    <div className="row"><span>Số lượng món</span>
      <button type="button" aria-label="Bớt số lượng" className="btn" style={{ minWidth: 44, minHeight: 44 }} disabled={quantity <= 1 || disabled} onClick={() => setQuantity(q => q - 1)}>−</button>
      <span>{quantity}</span>
      <button type="button" aria-label="Tăng số lượng" className="btn" style={{ minWidth: 44, minHeight: 44 }} disabled={quantity >= 999 || disabled} onClick={() => setQuantity(q => q + 1)}>+</button>
    </div>
    <label className="f">Ghi chú món<input className="in" maxLength={500} value={note} onChange={e => setNote(e.target.value)} /></label>
    <div className="row">
      <button type="button" className="btn" disabled={disabled} onClick={onCancel}>Hủy</button>
      <button type="button" className="btn p" disabled={disabled || variantId === null || Object.keys(errors).length > 0} onClick={() => {
        if (variantId === null) return;
        const label = groups.flatMap(g => g.values.filter(v => selected.includes(v.id)).map(v => `${g.name}: ${v.name}`)).join(', ');
        onConfirm({ variantId, optionValueIds: selected, quantity, note, label });
      }}>Thêm vào đơn</button>
    </div>
  </div>;
}
