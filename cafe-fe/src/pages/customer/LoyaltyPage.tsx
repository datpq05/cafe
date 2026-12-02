import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { EmptyState, ErrorState, Skeleton, Tabs, Toast } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';

export function LoyaltyPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const session = useCustomerSession((s) => s.session);
  const [tab, setTab] = useState<'rewards' | 'vouchers' | 'history'>('rewards');
  const [actionError, setActionError] = useState('');
  const [notice, setNotice] = useState('');
  const [redeemingId, setRedeemingId] = useState<number | null>(null);

  const loyaltyQuery = useQuery({
    queryKey: ['customer-loyalty', session?.customer.id],
    queryFn: ({ signal }) => customerService.loyalty(signal),
    enabled: Boolean(session),
  });
  const rewardsQuery = useQuery({
    queryKey: ['customer-rewards', session?.customer.id],
    queryFn: ({ signal }) => customerService.rewards(signal),
    enabled: Boolean(session),
  });
  const vouchersQuery = useQuery({
    queryKey: ['customer-vouchers', session?.customer.id],
    queryFn: ({ signal }) => customerService.vouchers(signal),
    enabled: Boolean(session),
  });
  const historyQuery = useQuery({
    queryKey: ['customer-loyalty-history', session?.customer.id],
    queryFn: ({ signal }) => customerService.pointsHistory(signal),
    enabled: Boolean(session),
  });

  if (!session) {
    return (
      <main className="ph"><div className="scr">
        <EmptyState
          title="Đăng nhập để xem điểm thưởng"
          description="Tích điểm từ mỗi đơn hoàn thành và đổi phiếu quà."
          actionLabel="Đăng nhập"
          onAction={() => void navigate('/login?redirect=/loyalty')}
        />
      </div></main>
    );
  }

  if (loyaltyQuery.isPending) {
    return (
      <main className="ph"><div className="scr">
        <Skeleton title="Đang tải điểm và hạng thành viên" />
      </div></main>
    );
  }

  if (loyaltyQuery.isError) {
    return (
      <main className="ph"><div className="scr">
        <ErrorState
          title="Không tải được thông tin tích điểm"
          description={loyaltyQuery.error instanceof Error ? loyaltyQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void loyaltyQuery.refetch()}
        />
      </div></main>
    );
  }

  const loyalty = loyaltyQuery.data;

  async function handleRedeem(rewardId: number) {
    setRedeemingId(rewardId);
    setActionError('');
    setNotice('');
    try {
      await customerService.redeemReward(rewardId);
      setNotice('Đã đổi quà thành công! Xem mã ở mục Phiếu của tôi.');
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['customer-loyalty'] }),
        qc.invalidateQueries({ queryKey: ['customer-vouchers'] }),
        qc.invalidateQueries({ queryKey: ['customer-loyalty-history'] }),
      ]);
      setTab('vouchers');
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Không đổi được phần thưởng.');
    } finally {
      setRedeemingId(null);
    }
  }

  return (
    <main className="ph">
      <div className="scr">
        <h1>Điểm thưởng & Hạng</h1>
        <section
          className="col"
          style={{ background: 'var(--color-dark)', color: 'var(--color-text-on-dark)', borderRadius: 22, padding: 22 }}
        >
          <div className="sb">
            <b style={{ fontSize: 36 }}>{loyalty.pointsBalance} điểm</b>
            <span className="b">{loyalty.currentTier.name}</span>
          </div>
          {loyalty.tierProgressPercent != null && <div className="bar" role="progressbar" aria-label="Tiến độ hạng thành viên" aria-valuemin={0} aria-valuemax={100} aria-valuenow={loyalty.tierProgressPercent}><i style={{ width: `${loyalty.tierProgressPercent}%` }} /></div>}
          <span className="sm">
            {loyalty.nextTier
              ? `Còn ${formatVnd(loyalty.amountToNextTier)} để lên hạng ${loyalty.nextTier.name}`
              : 'Bạn đang ở hạng cao nhất'}
          </span>
          {loyalty.pointsToCheapestReward != null && <span className="sm">{loyalty.pointsToCheapestReward === 0 ? 'Bạn đã đủ điểm đổi quà' : `Còn ${loyalty.pointsToCheapestReward} điểm để đổi quà`}</span>}
        </section>

        <Tabs
          activeId={tab}
          onChange={(v) => setTab(v as 'rewards' | 'vouchers' | 'history')}
          items={[
            { id: 'rewards', label: 'Đổi quà' },
            { id: 'vouchers', label: 'Phiếu của tôi' },
            { id: 'history', label: 'Lịch sử điểm' },
          ]}
        />

        {actionError && <p role="alert" className="bad b7">{actionError}</p>}
        {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}

        {tab === 'rewards' && (
          rewardsQuery.isPending ? <Skeleton title="Đang tải quà" /> :
          rewardsQuery.isError ? <ErrorState description={rewardsQuery.error.message} onRetry={() => void rewardsQuery.refetch()} /> :
          !rewardsQuery.data.length ? <EmptyState title="Chưa có phần thưởng" description="Hiện chưa có phần thưởng khả dụng." /> :
          rewardsQuery.data.map((rw) => (
            <div key={rw.id} className="opt">
              <span>
                <b>{rw.name}</b>
                <br />
                <span className="sm mut">{rw.pointsCost} điểm · Hạn {rw.validDays} ngày</span>
              </span>
              <button
                type="button"
                className="btn s p"
                disabled={redeemingId === rw.id || loyalty.pointsBalance < rw.pointsCost}
                onClick={() => void handleRedeem(rw.id)}
              >
                Đổi quà
              </button>
            </div>
          ))
        )}

        {tab === 'vouchers' && (
          vouchersQuery.isPending ? <Skeleton title="Đang tải phiếu" /> :
          vouchersQuery.isError ? <ErrorState description={vouchersQuery.error.message} onRetry={() => void vouchersQuery.refetch()} /> :
          !vouchersQuery.data.length ? <EmptyState title="Bạn chưa có phiếu quà nào" description="Hãy đổi điểm để nhận phiếu giảm giá." /> :
          vouchersQuery.data.map((vc) => (
            <article key={vc.id} className="card col g4">
              <div className="sb">
                <b>{vc.rewardName}</b>
                <span className={`b ${vc.usedAt ? '' : 'g'}`}>{vc.usedAt ? 'Đã dùng' : 'Còn hiệu lực'}</span>
              </div>
              <span className="num sm" style={{ fontFamily: 'monospace' }}>{vc.code}</span>
              <span className="sm mut">Hết hạn: {formatDateTime(vc.expiresAt)}</span>
            </article>
          ))
        )}

        {tab === 'history' && (
          historyQuery.isPending ? <Skeleton title="Đang tải lịch sử điểm" /> :
          historyQuery.isError ? <ErrorState description={historyQuery.error.message} onRetry={() => void historyQuery.refetch()} /> :
          !historyQuery.data.length ? <EmptyState title="Chưa có giao dịch điểm" description="Điểm thưởng từ đơn hoàn thành sẽ hiện tại đây." /> :
          historyQuery.data.map((h) => (
            <div key={h.id} className="sb">
              <span>
                {h.reason ?? pointsKindLabel(h.kind)}
                <br />
                <span className="sm mut">{formatDateTime(h.createdAt)}</span>
              </span>
              <b className={h.points >= 0 ? 'ok' : 'bad'}>{h.points >= 0 ? `+${h.points}` : h.points}</b>
            </div>
          ))
        )}
      </div>
    </main>
  );
}
import { pointsKindLabel } from '../../utils/labels';
