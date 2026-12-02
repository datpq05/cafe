const vndFormatter = new Intl.NumberFormat('vi-VN', {
  style: 'currency',
  currency: 'VND',
  maximumFractionDigits: 0,
});

/**
 * Formats an integer VND amount using the `vi-VN` currency locale.
 * Rejects fractional or non-safe-integer numbers per Constitution II.
 */
export function formatVnd(amount: number): string {
  if (!Number.isSafeInteger(amount)) {
    throw new RangeError(`Số tiền VND phải là số nguyên an toàn, nhận được: ${amount}`);
  }
  const normalized = amount === 0 ? 0 : amount;
  return vndFormatter.format(normalized);
}
