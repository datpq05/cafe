import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { Badge, Button, Card, EmptyState, ErrorState, Skeleton, Tabs, Toast } from '../../components/ui';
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
    queryKey: ['customer-loyalty'],
    queryFn: ({ signal }) => customerService.loyalty(signal),
    enabled: Boolean(session),
  });
  const rewardsQuery = useQuery({
    queryKey: ['customer-rewards'],
    queryFn: ({ signal }) => customerService.rewards(signal),
    enabled: Boolean(session),
  });
  const vouchersQuery = useQuery({
    queryKey: ['customer-vouchers'],
    queryFn: ({ signal }) => customerService.vouchers(signal),
    enabled: Boolean(session),
  });
  const historyQuery = useQuery({
    queryKey: ['customer-loyalty-history'],
    queryFn: ({ signal }) => customerService.pointsHistory(signal),
    enabled: Boolean(session),
  });

  if (!session) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <EmptyState
          title="Đăng nhập để xem điểm thưởng"
          description="Tích điểm từ mỗi đơn hoàn thành và đổi phiếu quà."
          actionLabel="Đăng nhập"
          onAction={() => void navigate('/login?redirect=/loyalty')}
        />
      </main>
    );
  }

  if (loyaltyQuery.isPending) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <Skeleton title="Đang tải điểm và hạng thành viên" />
      </main>
    );
  }

  if (loyaltyQuery.isError) {
    return (
      <main className="mx-auto max-w-lg p-4">
        <ErrorState
          title="Không tải được thông tin tích điểm"
          description={loyaltyQuery.error instanceof Error ? loyaltyQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void loyaltyQuery.refetch()}
        />
      </main>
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
    <main className="mx-auto grid max-w-lg gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Điểm thưởng & Hạng</h1>
      <Card>
        <div className="grid gap-2">
          <div className="flex items-center justify-between">
            <span className="text-sm text-[var(--color-muted)]">Hạng hiện tại</span>
            <Badge variant="info">{loyalty.currentTier.name}</Badge>
          </div>
          <p className="text-2xl font-bold">{loyalty.pointsBalance} điểm</p>
          <p className="text-sm text-[var(--color-muted)]">
            {loyalty.nextTier
              ? `Còn ${formatVnd(loyalty.amountToNextTier)} để lên hạng ${loyalty.nextTier.name}`
              : 'Bạn đang ở hạng cao nhất'}
          </p>
        </div>
      </Card>

      <Tabs
        activeId={tab}
        onChange={(v) => setTab(v as 'rewards' | 'vouchers' | 'history')}
        items={[
          { id: 'rewards', label: 'Đổi quà' },
          { id: 'vouchers', label: 'Phiếu của tôi' },
          { id: 'history', label: 'Lịch sử điểm' },
        ]}
      />

      {actionError && <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">{actionError}</p>}
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}

      {tab === 'rewards' && (
        rewardsQuery.isPending ? <Skeleton title="Đang tải quà" /> :
        rewardsQuery.isError ? <ErrorState description={rewardsQuery.error.message} onRetry={() => void rewardsQuery.refetch()} /> :
        !rewardsQuery.data.length ? <EmptyState title="Chưa có phần thưởng" description="Hiện chưa có phần thưởng khả dụng." /> :
        <div className="grid gap-3">
          {rewardsQuery.data.map((rw) => (
            <Card key={rw.id}>
              <div className="flex items-center justify-between gap-2">
                <div>
                  <p className="font-semibold">{rw.name}</p>
                  <p className="text-xs text-[var(--color-muted)]">{rw.pointsCost} điểm · Hạn {rw.validDays} ngày</p>
                </div>
                <Button
                  size="sm"
                  variant="primary"
                  disabled={redeemingId === rw.id || loyalty.pointsBalance < rw.pointsCost}
                  onClick={() => void handleRedeem(rw.id)}
                >
                  Đổi quà
                </Button>
              </div>
            </Card>
          ))}
        </div>
      )}

      {tab === 'vouchers' && (
        vouchersQuery.isPending ? <Skeleton title="Đang tải phiếu" /> :
        vouchersQuery.isError ? <ErrorState description={vouchersQuery.error.message} onRetry={() => void vouchersQuery.refetch()} /> :
        !vouchersQuery.data.length ? <EmptyState title="Bạn chưa có phiếu quà nào" description="Hãy đổi điểm để nhận phiếu giảm giá." /> :
        <div className="grid gap-3">
          {vouchersQuery.data.map((vc) => (
            <Card key={vc.id}>
              <div className="grid gap-1 text-sm">
                <div className="flex items-center justify-between">
                  <span className="font-semibold">{vc.rewardName}</span>
                  <Badge variant={vc.usedAt ? 'neutral' : 'success'}>{vc.usedAt ? 'Đã dùng' : 'Còn hiệu lực'}</Badge>
                </div>
                <p className="font-mono text-xs">{vc.code}</p>
                <p className="text-xs text-[var(--color-muted)]">Hết hạn: {formatDateTime(vc.expiresAt)}</p>
              </div>
            </Card>
          ))}
        </div>
      )}

      {tab === 'history' && (
        historyQuery.isPending ? <Skeleton title="Đang tải lịch sử điểm" /> :
        historyQuery.isError ? <ErrorState description={historyQuery.error.message} onRetry={() => void historyQuery.refetch()} /> :
        !historyQuery.data.length ? <EmptyState title="Chưa có giao dịch điểm" description="Điểm thưởng từ đơn hoàn thành sẽ hiện tại đây." /> :
        <div className="grid gap-2">
          {historyQuery.data.map((h) => (
            <Card key={h.id}>
              <div className="flex items-center justify-between text-sm">
                <div>
                  <p className="font-medium">{h.reason ?? h.kind}</p>
                  <p className="text-xs text-[var(--color-muted)]">{formatDateTime(h.createdAt)}</p>
                </div>
                <span className={h.points >= 0 ? 'font-bold text-[var(--color-success)]' : 'font-bold text-[var(--color-danger)]'}>
                  {h.points >= 0 ? `+${h.points}` : h.points}
                </span>
              </div>
            </Card>
          ))}
        </div>
      )}
    </main>
  );
}
