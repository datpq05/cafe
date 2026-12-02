import { useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { EmptyState, MoneyInput, Skeleton } from '../../components/ui';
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
      <div className="col" style={{ maxWidth: 520, width: '100%', margin: '0 auto' }}>
        <h1>Đã chốt ca {closedResult.register}</h1>
        <section className="card col">
          <div className="sb"><span>Tiền thực đếm</span><b className="num">{formatVnd(closedResult.countedCash ?? 0)}</b></div>
          <div className="sb"><span>Tiền hệ thống phải có</span><b className="num">{formatVnd(closedResult.expectedCash ?? 0)}</b></div>
          <hr className="hr" />
          <div className="sb"><b>Chênh lệch</b><b className="num" style={{ fontSize: 24 }}>{formatVnd(closedResult.difference ?? 0)}</b></div>
        </section>
        <button type="button" className="btn a" onClick={() => void navigate('/pos')}>Quay về POS</button>
      </div>
    );
  }

  if (shiftQuery.isPending) {
    return <Skeleton title="Đang tải thông tin ca két" />;
  }

  if (!shiftQuery.data) {
    return (
      <>
        <h1>Chốt ca</h1>
        <EmptyState
          title="Chưa có ca két đang mở"
          description="Mở ca mới để bắt đầu thu tiền mặt."
          actionLabel="Mở ca két"
          onAction={() => void navigate('/pos/open-shift')}
        />
      </>
    );
  }

  return (
    <>
      <div className="head">
        <div>
          <h1>Chốt ca · Kiểm đếm tiền mặt</h1>
          <p className="mut">Nhập số tờ từng mệnh giá theo thực tế kiểm đếm. Số hệ thống chỉ hiện sau khi xác nhận chốt ca.</p>
        </div>
      </div>
      <div className="two">
        <section className="card col">
          <h2>Đếm tiền mặt</h2>
          {DENOMINATIONS.map((denom) => (
            <div key={denom} className="sb">
              <span className="num" style={{ width: 90 }}>{formatVnd(denom)}</span>
              <input
                type="number"
                min={0}
                aria-label={`Số tờ ${formatVnd(denom)}`}
                className="in num"
                style={{ width: 96, textAlign: 'right' }}
                value={counts[denom] ?? ''}
                onChange={(e) => {
                  const val = Math.max(0, Math.floor(Number(e.target.value) || 0));
                  setCounts((prev) => ({ ...prev, [denom]: val }));
                }}
              />
            </div>
          ))}
          <hr className="hr" />
          <div className="sb"><b>Tổng thực đếm</b><b className="num" style={{ fontSize: 24 }}>{formatVnd(countedCash)}</b></div>
        </section>
        <section className="card col">
          <h2>Bàn giao</h2>
          <MoneyInput label="Tiền để lại ca sau" value={leftForNext} onChange={setLeftForNext} />
          <label className="f">{needReason ? 'Lý do chênh lệch (bắt buộc)' : 'Ghi chú / Lý do chênh lệch'}
            <input className="in" value={reason} onChange={(e) => setReason(e.target.value)} />
          </label>
          {errorMsg && <p role="alert" className="bad">{errorMsg}</p>}
          <button type="button" className="btn a" disabled={submitting} onClick={() => void handleClose()}>
            {submitting ? 'Đang chốt ca...' : 'Xác nhận chốt ca'}
          </button>
        </section>
      </div>
    </>
  );
}
