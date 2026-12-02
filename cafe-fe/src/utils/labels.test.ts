import { describe, expect, it } from 'vitest';
import * as labels from './labels';

describe('nhãn enum tiếng Việt', () => {
  const exceptions = new Set(['VNPAY', 'g', 'ml']);
  const maps = Object.entries(labels).filter(([, value]) => typeof value === 'object');

  it('mọi bảng nhãn đều có giá trị và không để nguyên mã, trừ tên riêng và đơn vị', () => {
    expect(maps.length).toBeGreaterThan(0);
    for (const [name, map] of maps) {
      expect(Object.keys(map).length, name).toBeGreaterThan(0);
      for (const [code, label] of Object.entries(map)) {
        expect(typeof label, `${name}.${code}`).toBe('string');
        expect(String(label).trim(), `${name}.${code}`).not.toBe('');
        if (!exceptions.has(code)) expect(label, `${name}.${code}`).not.toBe(code);
      }
    }
  });
});
