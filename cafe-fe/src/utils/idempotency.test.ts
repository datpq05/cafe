import { describe, expect, it } from 'vitest';
import {
  createIdempotencyKey,
  isUuid,
  resolveIdempotencyKey,
} from './idempotency';

const UUID_V4_REGEX =
  /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

describe('idempotency utils', () => {
  it('generates valid unique UUID v4 keys', () => {
    const first = createIdempotencyKey();
    const second = createIdempotencyKey();

    expect(first).toMatch(UUID_V4_REGEX);
    expect(second).toMatch(UUID_V4_REGEX);
    expect(first).not.toBe(second);
    expect(isUuid(first)).toBe(true);
  });

  it('falls back to crypto.getRandomValues when randomUUID is unavailable', () => {
    const original = globalThis.crypto.randomUUID;
    Object.defineProperty(globalThis.crypto, 'randomUUID', {
      value: undefined,
      configurable: true,
    });
    try {
      const key = createIdempotencyKey();
      expect(key).toMatch(UUID_V4_REGEX);
      expect(isUuid(key)).toBe(true);
    } finally {
      Object.defineProperty(globalThis.crypto, 'randomUUID', {
        value: original,
        configurable: true,
      });
    }
  });

  it('preserves a valid existing key on retry and generates a new key only when omitted', () => {
    const existing = createIdempotencyKey();

    expect(resolveIdempotencyKey(existing)).toBe(existing);

    const fromUndefined = resolveIdempotencyKey();
    expect(isUuid(fromUndefined)).toBe(true);

    const fromNull = resolveIdempotencyKey(null);
    expect(isUuid(fromNull)).toBe(true);
  });

  it('throws when caller passes a malformed idempotency key', () => {
    expect(() => resolveIdempotencyKey('')).toThrow(RangeError);
    expect(() => resolveIdempotencyKey('   ')).toThrow(RangeError);
    expect(() => resolveIdempotencyKey('not-a-uuid')).toThrow(RangeError);
    expect(() => resolveIdempotencyKey('12345')).toThrow(RangeError);
  });

  it('rejects non-UUID strings', () => {
    expect(isUuid('')).toBe(false);
    expect(isUuid('not-a-uuid')).toBe(false);
    expect(isUuid('12345678-1234-1234-1234-123456789012')).toBe(true);
  });
});
