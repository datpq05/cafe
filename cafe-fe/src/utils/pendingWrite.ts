import { createIdempotencyKey } from './idempotency';

const STORAGE_KEY = 'artisan.pendingWrites';
export interface PendingWrite {
  operation: string;
  actorId: number;
  targetId: number;
  payload: string;
  key: string;
}
let fallback: PendingWrite[] = [];
let storageUnavailable = false;
function read(): PendingWrite[] {
  if (storageUnavailable) return fallback;
  try {
    const saved: unknown = JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? '[]');
    if (Array.isArray(saved)) fallback = saved.filter((entry): entry is PendingWrite =>
      entry && typeof entry.operation === 'string' && typeof entry.actorId === 'number'
      && typeof entry.targetId === 'number' && typeof entry.payload === 'string' && typeof entry.key === 'string');
  } catch { storageUnavailable = true; }
  return fallback;
}
function write(entries: PendingWrite[]) {
  fallback = entries;
  if (storageUnavailable) return;
  try { sessionStorage.setItem(STORAGE_KEY, JSON.stringify(entries)); } catch { storageUnavailable = true; }
}
export function pendingWrites(operation: string, actorId: number, targetId: number) {
  return read().filter(entry => entry.operation === operation && entry.actorId === actorId && entry.targetId === targetId);
}
/** Persist before sending. Unknown outcomes remain pending, including HTTP errors. */
export function beginPendingWrite(operation: string, actorId: number, targetId: number, payload: unknown): PendingWrite {
  const serialized = JSON.stringify(payload);
  const entries = read();
  const existing = entries.find(entry => entry.operation === operation && entry.actorId === actorId
    && entry.targetId === targetId && entry.payload === serialized);
  if (existing) return existing;
  const entry = { operation, actorId, targetId, payload: serialized, key: createIdempotencyKey() };
  write([...entries, entry]);
  return entry;
}
export function completePendingWrite(key: string) {
  write(read().filter(entry => entry.key !== key));
}
