import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { Badge, Button, Card, EmptyState, ErrorState, Input, Skeleton, Toast } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';
import type { CustomerProfile } from '../../types/customer';
import { formatVnd } from '../../utils/money';

export function ProfilePage() {
  const navigate = useNavigate();
  const { session, updateProfile, logout, lastGuestToken } = useCustomerSession();

  const meQuery = useQuery({
    queryKey: ['customer-me'],
    queryFn: ({ signal }) => customerService.me(signal),
    enabled: Boolean(session),
  });

  if (!session) {
    return (
      <main className="mx-auto grid max-w-md gap-4 p-4">
        <h1 className="font-serif text-2xl font-bold">Tài khoản khách hàng</h1>
        <EmptyState
          title="Bạn chưa đăng nhập"
          description="Đăng nhập bằng số điện thoại để tích điểm, đổi quà và xem lịch sử đơn hàng."
          actionLabel="Đăng nhập ngay"
          onAction={() => void navigate('/login?redirect=/profile')}
        />
        {lastGuestToken && (
          <Card>
            <div className="flex items-center justify-between">
              <span className="text-sm">Bạn có một đơn vừa đặt gần đây</span>
              <Link className="text-sm font-semibold underline" to={`/orders/${lastGuestToken}`}>
                Theo dõi đơn
              </Link>
            </div>
          </Card>
        )}
      </main>
    );
  }

  if (meQuery.isPending) {
    return (
      <main className="mx-auto max-w-md p-4">
        <Skeleton title="Đang tải hồ sơ khách hàng" />
      </main>
    );
  }

  if (meQuery.isError) {
    return (
      <main className="mx-auto max-w-md p-4">
        <ErrorState
          title="Không tải được hồ sơ"
          description={meQuery.error instanceof Error ? meQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void meQuery.refetch()}
        />
      </main>
    );
  }

  return (
    <ProfileDetails
      key={meQuery.data.id}
      profile={meQuery.data}
      onUpdated={updateProfile}
      onLogout={() => { logout(); void navigate('/'); }}
    />
  );
}

function ProfileDetails({
  profile,
  onUpdated,
  onLogout,
}: {
  profile: CustomerProfile;
  onUpdated: (p: CustomerProfile) => void;
  onLogout: () => void;
}) {
  const [fullName, setFullName] = useState(profile.fullName ?? '');
  const [email, setEmail] = useState(profile.email ?? '');
  const [address, setAddress] = useState(profile.address ?? '');
  const [taxCode, setTaxCode] = useState(profile.taxCode ?? '');
  const [companyName, setCompanyName] = useState(profile.companyName ?? '');
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState('');
  const [savedToast, setSavedToast] = useState('');

  async function handleSave() {
    if (!fullName.trim()) {
      setSaveError('Họ tên không được để trống.');
      return;
    }
    setSaving(true);
    setSaveError('');
    try {
      const updated = await customerService.updateMe({
        fullName: fullName.trim(),
        phone: profile.phone,
        email: email.trim() || null,
        address: address.trim() || null,
        taxCode: taxCode.trim() || null,
        companyName: companyName.trim() || null,
      });
      onUpdated(updated);
      setSavedToast('Đã cập nhật hồ sơ');
    } catch (err) {
      setSaveError(err instanceof Error ? err.message : 'Không lưu được hồ sơ.');
    } finally {
      setSaving(false);
    }
  }

  return (
    <main className="mx-auto grid max-w-md gap-4 p-4">
      <div className="flex items-center justify-between">
        <h1 className="font-serif text-2xl font-bold">Hồ sơ của tôi</h1>
        <Badge variant="info">{profile.tierName}</Badge>
      </div>

      <Card>
        <div className="grid grid-cols-2 gap-3 text-sm">
          <div>
            <p className="text-[var(--color-muted)]">Điểm hiện có</p>
            <p className="text-lg font-bold">{profile.pointsBalance} điểm</p>
          </div>
          <div>
            <p className="text-[var(--color-muted)]">Tổng chi tiêu</p>
            <p className="text-lg font-bold">{formatVnd(profile.totalSpent)}</p>
          </div>
        </div>
      </Card>

      <Card>
        <div className="grid gap-3">
          <Input label="Họ tên" value={fullName} onChange={(e) => setFullName(e.target.value)} />
          <Input label="Số điện thoại" value={profile.phone ?? ''} disabled />
          <Input label="Email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} />
          <Input label="Địa chỉ" value={address} onChange={(e) => setAddress(e.target.value)} />
          <Input label="Tên công ty (xuất HĐĐT)" value={companyName} onChange={(e) => setCompanyName(e.target.value)} />
          <Input label="Mã số thuế" value={taxCode} onChange={(e) => setTaxCode(e.target.value)} />
          {saveError && <p role="alert" className="text-sm text-[var(--color-danger)]">{saveError}</p>}
          <Button variant="primary" disabled={saving} onClick={() => void handleSave()}>
            {saving ? 'Đang lưu...' : 'Lưu thông tin'}
          </Button>
        </div>
      </Card>

      <div className="flex flex-wrap gap-3 text-sm font-semibold">
        <Link className="underline" to="/favorites">Món yêu thích</Link>
        <Link className="underline" to="/notifications">Thông báo</Link>
        <Link className="underline" to="/loyalty">Điểm & Quà</Link>
      </div>

      <Button variant="ghost" onClick={onLogout}>
        Đăng xuất
      </Button>

      {savedToast && <Toast variant="success" message={savedToast} onClose={() => setSavedToast('')} />}
    </main>
  );
}
