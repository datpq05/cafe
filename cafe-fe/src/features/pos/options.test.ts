import { describe, expect, it } from 'vitest';
import type { MenuOptionGroup } from '../../types/menu';
import { validateSelection } from './options';

const group: MenuOptionGroup = { id: 1, name: 'Topping', kind: 'TOPPING', required: true, minSelect: 2, maxSelect: 2, values: [
  { id: 1, groupId: 1, name: 'A', price: 0, available: true, displayOrder: 0 },
  { id: 2, groupId: 1, name: 'B', price: 0, available: true, displayOrder: 1 },
  { id: 3, groupId: 1, name: 'C', price: 0, available: true, displayOrder: 2 },
  { id: 4, groupId: 1, name: 'D', price: 0, available: false, displayOrder: 3 },
] };
describe('validateSelection', () => {
  it('chấp nhận đủ tùy chọn', () => expect(validateSelection([group], [1, 2])).toEqual({}));
  it('báo thiếu bắt buộc', () => expect(validateSelection([group], [])[1]).toContain('bắt buộc'));
  it('báo dưới tối thiểu', () => expect(validateSelection([group], [1])[1]).toContain('tối thiểu 2'));
  it('báo vượt tối đa', () => expect(validateSelection([group], [1, 2, 3])[1]).toContain('tối đa 2'));
  it('báo lựa chọn hết hàng', () => expect(validateSelection([group], [1, 4])[1]).toContain('hết hàng'));
});
