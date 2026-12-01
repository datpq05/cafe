const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

function formatUuidV4Bytes(bytes: Uint8Array): string {
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0'));
  return [
    hex.slice(0, 4).join(''),
    hex.slice(4, 6).join(''),
    hex.slice(6, 8).join(''),
    hex.slice(8, 10).join(''),
    hex.slice(10, 16).join(''),
  ].join('-');
}

/**
 * Generates a fresh RFC 4122 UUID v4 for `Idempotency-Key` headers.
 * Falls back to `crypto.getRandomValues` when `crypto.randomUUID` is absent
 * (e.g. non-HTTPS local LAN POS contexts).
 */
export function createIdempotencyKey(): string {
  const cryptoApi = globalThis.crypto;
  if (typeof cryptoApi?.randomUUID === 'function') {
    return cryptoApi.randomUUID();
  }
  if (typeof cryptoApi?.getRandomValues === 'function') {
    const bytes = new Uint8Array(16);
    cryptoApi.getRandomValues(bytes);
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    return formatUuidV4Bytes(bytes);
  }
  throw new Error('Trình duyệt không hỗ trợ tạo UUID an toàn cho Idempotency-Key');
}

/**
 * Validates whether a string matches standard UUID format.
 */
export function isUuid(value: string): boolean {
  return UUID_REGEX.test(value);
}

/**
 * Reuses an existing valid UUID across retries of the same intent,
 * creates a new one only when no key is provided (`undefined` or `null`),
 * and throws if a caller passes a malformed key (FR-004).
 */
export function resolveIdempotencyKey(existingKey?: string | null): string {
  if (existingKey === undefined || existingKey === null) {
    return createIdempotencyKey();
  }
  if (!isUuid(existingKey)) {
    throw new RangeError('Idempotency-Key phải là UUID hợp lệ');
  }
  return existingKey;
}
