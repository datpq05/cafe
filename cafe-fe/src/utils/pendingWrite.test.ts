import { beforeEach, expect, it } from 'vitest';
import { beginPendingWrite, completePendingWrite, pendingWrites } from './pendingWrite';

beforeEach(() => sessionStorage.clear());

it('giữ khóa theo người thao tác, người nhận và nội dung, chỉ xóa sau thành công', () => {
  const first = beginPendingWrite('advance', 1, 2, { amount: 1000, note: 'ứng' });
  expect(beginPendingWrite('advance', 1, 2, { amount: 1000, note: 'ứng' }).key).toBe(first.key);
  expect(beginPendingWrite('advance', 1, 2, { amount: 2000, note: 'ứng' }).key).not.toBe(first.key);
  expect(beginPendingWrite('advance', 3, 2, { amount: 1000, note: 'ứng' }).key).not.toBe(first.key);
  expect(pendingWrites('advance', 1, 2)).toHaveLength(2);
  completePendingWrite(first.key);
  expect(pendingWrites('advance', 1, 2)).toHaveLength(1);
});
