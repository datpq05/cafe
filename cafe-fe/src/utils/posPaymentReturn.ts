const PREFIX = 'artisan.pos.payment-return.';
const MAX_AGE_MS = 24 * 60 * 60 * 1000;

/** Chỉ lưu mã đơn POS, không lưu token hoặc trạng thái thanh toán. */
export function rememberPosPayment(txnRef: string, orderId: number): void {
  try {
    localStorage.setItem(PREFIX + txnRef, JSON.stringify({ orderId, createdAt: Date.now() }));
  } catch {
    // Trình duyệt chặn storage: POS vẫn tiếp tục theo dõi giao dịch ở tab gốc.
  }
}

export function findPosPayment(txnRef: string): number | null {
  try {
    const value = localStorage.getItem(PREFIX + txnRef);
    if (!value) return null;
    const data: unknown = JSON.parse(value);
    if (!data || typeof data !== 'object') return null;
    const { orderId, createdAt } = data as { orderId?: unknown; createdAt?: unknown };
    if (typeof orderId !== 'number' || !Number.isSafeInteger(orderId) || orderId <= 0
        || typeof createdAt !== 'number' || !Number.isFinite(createdAt)
        || createdAt > Date.now() || Date.now() - createdAt > MAX_AGE_MS) return null;
    return orderId;
  } catch {
    return null;
  }
}
