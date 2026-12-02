export const BUSINESS_TIMEZONE = 'Asia/Ho_Chi_Minh';

const VI_LOCALE = 'vi-VN';

const dateFormatter = new Intl.DateTimeFormat(VI_LOCALE, {
  timeZone: BUSINESS_TIMEZONE,
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
});

const timeFormatter = new Intl.DateTimeFormat(VI_LOCALE, {
  timeZone: BUSINESS_TIMEZONE,
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

const dateTimeFormatter = new Intl.DateTimeFormat(VI_LOCALE, {
  timeZone: BUSINESS_TIMEZONE,
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

const ISO_8601_WITH_TZ_REGEX =
  /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2})(?:\.\d{1,9})?)?(?:Z|([+-])(\d{2}):?(\d{2}))$/i;

function isValidIsoWithTimezone(trimmed: string): boolean {
  const match = ISO_8601_WITH_TZ_REGEX.exec(trimmed);
  if (!match) return false;

  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const hour = Number(match[4]);
  const minute = Number(match[5]);
  const second = match[6] !== undefined ? Number(match[6]) : 0;

  if (month < 1 || month > 12 || hour > 23 || minute > 59 || second > 59) {
    return false;
  }

  if (match[8] !== undefined && match[9] !== undefined) {
    const offsetHour = Number(match[8]);
    const offsetMinute = Number(match[9]);
    if (offsetHour > 23 || offsetMinute > 59) {
      return false;
    }
  }

  const calendarCheck = new Date(0);
  calendarCheck.setUTCFullYear(year, month - 1, day);
  return (
    calendarCheck.getUTCFullYear() === year &&
    calendarCheck.getUTCMonth() === month - 1 &&
    calendarCheck.getUTCDate() === day
  );
}

function toValidDate(value: Date | string | number): Date {
  if (typeof value === 'string') {
    const trimmed = value.trim();
    if (!isValidIsoWithTimezone(trimmed)) {
      throw new RangeError(
        `Thời gian phải theo chuẩn ISO-8601 hợp lệ có múi giờ (Z hoặc offset): ${value}`
      );
    }
    const parsed = new Date(trimmed);
    if (Number.isNaN(parsed.getTime())) {
      throw new RangeError(`Thời gian không hợp lệ: ${value}`);
    }
    return parsed;
  }
  if (typeof value === 'number' && !Number.isFinite(value)) {
    throw new RangeError(`Thời gian không hợp lệ: ${value}`);
  }
  const date = value instanceof Date ? new Date(value.getTime()) : new Date(value);
  if (Number.isNaN(date.getTime())) {
    throw new RangeError(`Thời gian không hợp lệ: ${String(value)}`);
  }
  return date;
}

const LOCAL_DATE_REGEX = /^(\d{4})-(\d{2})-(\d{2})$/;

function isRealCalendarDate(year: number, month: number, day: number): boolean {
  if (month < 1 || month > 12 || day < 1) return false;
  const check = new Date(0);
  check.setUTCFullYear(year, month - 1, day);
  return check.getUTCFullYear() === year && check.getUTCMonth() === month - 1 && check.getUTCDate() === day;
}

/**
 * Formats a date into `dd/MM/yyyy` in `Asia/Ho_Chi_Minh` (`vi-VN`).
 * Cũng nhận ngày thuần `YYYY-MM-DD` (LocalDate của backend: hạn trả, ngày làm, ngày kinh doanh…):
 * định dạng thẳng, không quy đổi múi giờ để không lệch ngày.
 */
export function formatDate(value: Date | string | number): string {
  if (typeof value === 'string') {
    const local = LOCAL_DATE_REGEX.exec(value.trim());
    if (local) {
      const [, year, month, day] = local;
      if (!isRealCalendarDate(Number(year), Number(month), Number(day))) {
        throw new RangeError(`Ngày không hợp lệ: ${value}`);
      }
      return `${day}/${month}/${year}`;
    }
  }
  return dateFormatter.format(toValidDate(value));
}

/**
 * Formats a time into 24-hour `HH:mm` in `Asia/Ho_Chi_Minh` (`vi-VN`).
 */
export function formatTime(value: Date | string | number): string {
  return timeFormatter.format(toValidDate(value));
}

/**
 * Formats a date and time into `HH:mm dd/MM/yyyy` in `Asia/Ho_Chi_Minh` (`vi-VN`).
 */
export function formatDateTime(value: Date | string | number): string {
  // Ngày thuần (không có giờ) thì chỉ hiện ngày, không làm hỏng cả màn hình
  if (typeof value === 'string' && LOCAL_DATE_REGEX.test(value.trim())) return formatDate(value);
  return dateTimeFormatter.format(toValidDate(value));
}
