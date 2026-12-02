import type { MenuOptionGroup } from '../../types/menu';

export function validateSelection(groups: MenuOptionGroup[], selected: number[]): Record<number, string> {
  const errors: Record<number, string> = {};
  for (const group of groups) {
    const values = group.values.filter(value => selected.includes(value.id));
    if (values.some(value => !value.available)) errors[group.id] = `${group.name}: lựa chọn đã hết hàng.`;
    else if (!values.length && group.required) errors[group.id] = `${group.name}: vui lòng chọn tùy chọn bắt buộc.`;
    else if (values.length < group.minSelect) errors[group.id] = `${group.name}: chọn tối thiểu ${group.minSelect}.`;
    else if (values.length > group.maxSelect) errors[group.id] = `${group.name}: chọn tối đa ${group.maxSelect}.`;
  }
  return errors;
}
