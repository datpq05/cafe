import { useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { Button, Card, EmptyState, Input, MoneyInput, Skeleton } from '../../components/ui';
import { ApiRequestError } from '../../services/http';
import { posService } from '../../services/pos.service';
import type { CashShiftResponse } from '../../types/pos';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';

const DENOMINATIONS = [500_000, 200_000, 100_000, 50_000, 20_000, 10_000, 5_000, 2_000, 1_000] as const;

export function CloseShiftPage() {
  const navigate = useNavigate();
  const [counts, setCounts] = useState<Record<number, number>>({});
  const [leftForNext, setLeftForNext] = useState(0);
  const [reason, setReason] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [needReason, setNeedReason] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [closedResult, setClosedResult] = useState<CashShiftResponse | null>(null);
  const idempotencyKeyRef = useRef(createIdempotencyKey());

  const shiftQuery = useQuery({
    queryKey: ['pos-cash-shift', 'POS-1'],
    queryFn: ({ signal }) => posService.currentCashShift('POS-1', signal),
    retry: false,
  });

  const countedCash = DENOMINATIONS.reduce((sum, denom) => sum + denom * (counts[denom] ?? 0), 0);

  async function handleClose() {
    if (!shiftQuery.data) return;
    setSubmitting(true);
    setErrorMsg('');
    try {
      const closed = await posService.closeCashShift(
        shiftQuery.data.id,
        {
          countedCash,
          leftForNext,
          reason: reason.trim() || undefined,
        },
        idempotencyKeyRef.current,
      );
      setClosedResult(closed);
    } catch (err) {
      if (err instanceof ApiRequestError && err.code === 'CASH_REASON_REQUIRED') {
        setNeedReason(true);
        idempotencyKeyRef.current = createIdempotencyKey();
        setErrorMsg('Tiền thực đếm có chênh lệch, vui lòng nhập lý do trước khi chốt.');
      } else {
        setErrorMsg(err instanceof Error ? err.message : 'Không chốt được ca két.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  if (closedResult) {
    return (
      <main className="mx-auto grid max-w-lg gap-4 p-4">
        <h1 className="font-serif text-2xl font-bold">Đã chốt ca {closedResult.register}</h1>
        <Card>
          <div className="grid gap-2 text-sm">
            <div className="flex justify-between">
              <span>Tiền thực đếm</span>
              <span className="font-semibold">{formatVnd(closedResult.countedCash ?? 0)}</span>
            </div>
            <div className="flex justify-between">
              <span>Tiền hệ thống phải có</span>
              <span className="font-semibold">{formatVnd(closedResult.expectedCash ?? 0)}</span>
            </div>
            <div className="flex justify-between border-t border-[var(--color-border)] pt-2 text-base font-bold">
              <span>Chênh lệch</span>
              <span>{formatVnd(closedResult.difference ?? 0)}</span>
            </div>
          </div>
        </Card>
        <Button variant="primary" onClick={() => void navigate('/pos')}>
          Quay về POS
        </Button>
      </main>
    );
  }

  if (shiftQuery.isPending) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <Skeleton title="Đang tải thông tin ca két" />
      </main>
    );
  }

  if (!shiftQuery.data) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <h1 className="mb-3 font-serif text-2xl font-bold">Chốt ca</h1>
        <EmptyState
          title="Chưa có ca két đang mở"
          description="Mở ca mới để bắt đầu thu tiền mặt."
          actionLabel="Mở ca két"
          onAction={() => void navigate('/pos/open-shift')}
        />
      </main>
    );
  }

  return (
    <main className="mx-auto grid max-w-lg gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Chốt ca · Kiểm đếm tiền mặt</h1>
      <p className="text-sm text-[var(--color-muted)]">
        Nhập số tờ từng mệnh giá theo thực tế kiểm đếm. Số hệ thống chỉ hiện sau khi xác nhận chốt ca.
      </p>

      <Card>
        <div className="grid gap-2">
          {DENOMINATIONS.map((denom) => (
            <div key={denom} className="flex items-center justify-between gap-3">
              <span className="text-sm font-medium">{formatVnd(denom)}</span>
              <input
                type="number"
                min={0}
                aria-label={`Số tờ ${formatVnd(denom)}`}
                className="w-24 rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] px-2 py-1 text-right text-sm"
                value={counts[denom] ?? ''}
                onChange={(e) => {
                  const val = Math.max(0, Math.floor(Number(e.target.value) || 0));
                  setCounts((prev) => ({ ...prev, [denom]: val }));
                }}
              />
            </div>
          ))}
          <div className="flex justify-between border-t border-[var(--color-border)] pt-2 text-base font-bold">
            <span>Tổng thực đếm</span>
            <span>{formatVnd(countedCash)}</span>
          </div>
        </div>
      </Card>

      <Card>
        <div className="grid gap-3">
          <MoneyInput label="Tiền để lại ca sau" value={leftForNext} onChange={setLeftForNext} />
          <Input
            label={needReason ? 'Lý do chênh lệch (bắt buộc)' : 'Ghi chú / Lý do chênh lệch'}
            value={reason}
            onChange={(e) => setReason(e.target.value)}
          />
          {errorMsg && <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">{errorMsg}</p>}
          <Button variant="primary" disabled={submitting} onClick={() => void handleClose()}>
            {submitting ? 'Đang chốt ca...' : 'Xác nhận chốt ca'}
          </Button>
        </div>
      </Card>
    </main>
  );
}
