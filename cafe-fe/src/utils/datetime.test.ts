import { describe, expect, it } from 'vitest';
import { BUSINESS_TIMEZONE, formatDate, formatDateTime, formatTime } from './datetime';

describe('datetime utils', () => {
  it('uses Asia/Ho_Chi_Minh as the business timezone', () => {
    expect(BUSINESS_TIMEZONE).toBe('Asia/Ho_Chi_Minh');
  });

  it('formats UTC ISO strings into Asia/Ho_Chi_Minh vi-VN date, time, and datetime', () => {
    // 2026-12-01T17:05:00Z is 2026-12-02 00:05:00 in Asia/Ho_Chi_Minh (+07:00)
    const utcMidnightCross = '2026-12-01T17:05:00Z';

    expect(formatDate(utcMidnightCross)).toBe('02/12/2026');
    expect(formatTime(utcMidnightCross)).toBe('00:05');
    expect(formatDateTime(utcMidnightCross)).toBe('00:05 02/12/2026');
  });

  it('accepts Date instances, timestamps, and offset ISO strings', () => {
    const withOffset = '2026-12-01T20:42:08+07:00';
    const asDate = new Date(withOffset);
    const asMs = asDate.getTime();

    expect(formatDate(asDate)).toBe('01/12/2026');
    expect(formatTime(asMs)).toBe('20:42');
    expect(formatDateTime(withOffset)).toBe('20:42 01/12/2026');
  });

  it('formats exact midnight 00:00 in Asia/Ho_Chi_Minh without falling back to 24:00', () => {
    // 2026-12-01T17:00:00Z is exactly 2026-12-02 00:00:00 +07:00
    const exactMidnightVn = '2026-12-01T17:00:00Z';

    expect(formatDate(exactMidnightVn)).toBe('02/12/2026');
    expect(formatTime(exactMidnightVn)).toBe('00:00');
    expect(formatDateTime(exactMidnightVn)).toBe('00:00 02/12/2026');
  });

  it('keeps UTC+7 in July (no daylight saving shift)', () => {
    // 2026-07-15T10:30:00Z is 2026-07-15 17:30:00 +07:00
    const julyUtc = '2026-07-15T10:30:00Z';

    expect(formatDate(julyUtc)).toBe('15/07/2026');
    expect(formatTime(julyUtc)).toBe('17:30');
    expect(formatDateTime(julyUtc)).toBe('17:30 15/07/2026');
  });

  it('rejects datetime strings missing Z or timezone offset (D17)', () => {
    expect(() => formatDate('2026-12-01T20:42:08')).toThrow(RangeError);
    // Ngày thuần (LocalDate) từ backend: định dạng thẳng, không lệch múi giờ
    expect(formatDate('2026-12-17')).toBe('17/12/2026');
    expect(formatDate('2026-01-01')).toBe('01/01/2026');
    expect(() => formatDate('2026-02-30')).toThrow(RangeError);
    expect(() => formatTime('2026-12-01T20:42:08')).toThrow(RangeError);
    expect(() => formatDateTime('2026-12-01T20:42:08')).toThrow(RangeError);
    // D17 áp dụng cho thời điểm; ngày thuần (LocalDate như hạn trả, ngày kinh doanh) đã là ngày theo giờ VN nên được nhận.
    expect(() => formatDate('2026-12-01 20:42:08+07:00')).toThrow(RangeError);
  });

  it('rejects non-existent calendar dates like 2026-02-30', () => {
    expect(() => formatDate('2026-02-30T10:00:00Z')).toThrow(RangeError);
    expect(() => formatDate('2026-02-29T10:00:00Z')).toThrow(RangeError);
    expect(() => formatDate('2026-13-01T10:00:00Z')).toThrow(RangeError);
    expect(formatDate('2024-02-29T10:00:00Z')).toBe('29/02/2024');
  });

  it('accepts an ISO date with a year below 100', () => {
    expect(formatDate('0099-01-01T00:00:00Z')).toBe('01/01/99');
  });

  it('throws RangeError for invalid date inputs', () => {
    expect(() => formatDate('')).toThrow(RangeError);
    expect(() => formatDate('not-a-date')).toThrow(RangeError);
    expect(() => formatTime(Number.NaN)).toThrow(RangeError);
    expect(() => formatDateTime(new Date('invalid'))).toThrow(RangeError);
  });
});

describe('formatDateTime với ngày thuần', () => {
  it('chỉ hiện ngày thay vì làm hỏng màn hình', () => {
    expect(formatDateTime('2026-12-17')).toBe('17/12/2026');
  });
});
