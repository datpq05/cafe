import { describe, expect, it } from 'vitest';
import { formatVnd } from './money';

describe('formatVnd', () => {
  it('formats integer VND amounts using vi-VN currency rules', () => {
    expect(formatVnd(0)).toBe('0\u00a0₫');
    expect(formatVnd(45000)).toBe('45.000\u00a0₫');
    expect(formatVnd(1250000)).toBe('1.250.000\u00a0₫');
    expect(formatVnd(Number.MAX_SAFE_INTEGER)).toBe('9.007.199.254.740.991\u00a0₫');
  });

  it('normalizes negative zero and formats negative integer amounts', () => {
    expect(formatVnd(-0)).toBe('0\u00a0₫');
    expect(formatVnd(-15000)).toBe('-15.000\u00a0₫');
  });

  it('rejects fractional numbers, NaN, and Infinity', () => {
    expect(() => formatVnd(45000.5)).toThrow(RangeError);
    expect(() => formatVnd(0.1)).toThrow(RangeError);
    expect(() => formatVnd(Number.NaN)).toThrow(RangeError);
    expect(() => formatVnd(Number.POSITIVE_INFINITY)).toThrow(RangeError);
    expect(() => formatVnd(Number.MAX_SAFE_INTEGER + 1)).toThrow(RangeError);
  });
});
