import type { CartLine, MenuProduct } from '../../types/menu';

function validAmount(value: number) {
  return Number.isSafeInteger(value) && value >= 0;
}
/** Public menu does not yet quote paid options. Never treat an unknown choice as free. */
export function estimateLine(line: CartLine, product?: MenuProduct): number | null {
  if (product?.id !== line.productId || product.status !== 'ACTIVE' || line.optionIds.length > 0
    || !Number.isSafeInteger(line.quantity) || line.quantity < 1) return null;
  const variant = product.variants.find(item => item.id === line.variantId);
  if (!variant || !validAmount(variant.price)) return null;
  const amount = line.quantity * variant.price;
  return validAmount(amount) ? amount : null;
}
export function estimateCart(amounts: (number | null)[]): number | null {
  let total = 0;
  for (const amount of amounts) {
    if (amount === null || !validAmount(amount)) return null;
    total += amount;
  }
  return validAmount(total) ? total : null;
}
