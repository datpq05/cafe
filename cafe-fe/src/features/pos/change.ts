/** Tiền thối không âm; các giá trị đều là số nguyên VND. */
export function calculateChange(tendered: number, remaining: number): number {
  return Math.max(0, tendered - remaining);
}
