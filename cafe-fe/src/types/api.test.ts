import { describe, expect, expectTypeOf, it } from 'vitest';
import { calculateTotalPages, type PageResponse } from './api';

describe('types/api PageResponse', () => {
  it('matches the backend pagination field names', () => {
    expectTypeOf<keyof PageResponse<unknown>>().toEqualTypeOf<'items' | 'page' | 'size' | 'total'>();
  });
});

describe('types/api calculateTotalPages', () => {
  it('computes total pages from total and size', () => {
    expect(calculateTotalPages(0, 10)).toBe(0);
    expect(calculateTotalPages(1, 10)).toBe(1);
    expect(calculateTotalPages(20, 10)).toBe(2);
    expect(calculateTotalPages(21, 10)).toBe(3);
    expect(calculateTotalPages(10, 0)).toBe(0);
    expect(calculateTotalPages(-5, 10)).toBe(0);
  });
});
