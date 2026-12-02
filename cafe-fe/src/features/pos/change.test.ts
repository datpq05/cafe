import { describe, expect, it } from 'vitest';
import { calculateChange } from './change';

describe('tiền thối', () => {
  it.each([[40000, 50000, 0], [50000, 50000, 0], [70000, 50000, 20000]])(
    'khách đưa %i, phải thu %i, thối %i',
    (tendered, due, change) => expect(calculateChange(tendered, due)).toBe(change),
  );
});
