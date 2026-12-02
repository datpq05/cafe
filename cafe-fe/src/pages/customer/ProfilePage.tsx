import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { EmptyState, ErrorState, Skeleton, Toast } from '../../components/ui';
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
      <main className="ph"><div className="scr">
        <h1>Tài khoản khách hàng</h1>
        <EmptyState
          title="Bạn chưa đăng nhập"
          description="Đăng nhập bằng số điện thoại để tích điểm, đổi quà và xem lịch sử đơn hàng."
          actionLabel="Đăng nhập ngay"
          onAction={() => void navigate('/login?redirect=/profile')}
        />
        {lastGuestToken && (
          <section className="card sb">
            <span>Bạn có một đơn vừa đặt gần đây</span>
            <Link className="btn s" to={`/orders/${lastGuestToken}`}>Theo dõi đơn</Link>
          </section>
        )}
      </div></main>
    );
  }

  if (meQuery.isPending) {
    return (
      <main className="ph"><div className="scr">
        <Skeleton title="Đang tải hồ sơ khách hàng" />
      </div></main>
    );
  }

  if (meQuery.isError) {
    return (
      <main className="ph"><div className="scr">
        <ErrorState
          title="Không tải được hồ sơ"
          description={meQuery.error instanceof Error ? meQuery.error.message : 'Vui lòng thử lại.'}
          onRetry={() => void meQuery.refetch()}
        />
      </div></main>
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

  const initials = (profile.fullName || '?')
    .split(/\s+/)
    .filter(Boolean)
    .slice(-2)
    .map((w) => w[0]?.toUpperCase() ?? '')
    .join('');

  return (
    <main className="ph">
      <div className="scr">
        <div className="row">
          <span className="av" aria-hidden="true" style={{ width: 56, height: 56, fontSize: 18 }}>{initials}</span>
          <div className="grow">
            <h1>Hồ sơ của tôi</h1>
            <span className="mut">{profile.phone ?? ''}</span>
          </div>
          <span className="b u">{profile.tierName}</span>
        </div>

        <section className="card fg">
          <div>
            <span className="mut sm">Điểm hiện có</span>
            <br />
            <b className="num" style={{ fontSize: 'var(--text-lg)' }}>{profile.pointsBalance} điểm</b>
          </div>
          <div>
            <span className="mut sm">Tổng chi tiêu</span>
            <br />
            <b className="num" style={{ fontSize: 'var(--text-lg)' }}>{formatVnd(profile.totalSpent)}</b>
          </div>
        </section>

        <Link className="opt" to="/orders"><b>Đơn hàng</b><span className="mut">›</span></Link>
        <Link className="opt" to="/favorites"><b>Món yêu thích</b><span className="mut">›</span></Link>
        <Link className="opt" to="/loyalty"><b>Điểm & Quà</b><span className="mut">›</span></Link>
        <Link className="opt" to="/notifications"><b>Thông báo</b><span className="mut">›</span></Link>

        <section className="card col">
          <h2>Thông tin cá nhân</h2>
          <label className="f">
            Họ tên
            <input className="in" value={fullName} onChange={(e) => setFullName(e.target.value)} />
          </label>
          <label className="f">
            Số điện thoại
            <input className="in" value={profile.phone ?? ''} disabled />
          </label>
          <label className="f">
            Email
            <input className="in" type="email" value={email} onChange={(e) => setEmail(e.target.value)} />
          </label>
          <label className="f">
            Địa chỉ
            <input className="in" value={address} onChange={(e) => setAddress(e.target.value)} />
          </label>
          <label className="f">
            Tên công ty (xuất HĐĐT)
            <input className="in" value={companyName} onChange={(e) => setCompanyName(e.target.value)} />
          </label>
          <label className="f">
            Mã số thuế
            <input className="in" value={taxCode} onChange={(e) => setTaxCode(e.target.value)} />
          </label>
          {saveError && <p role="alert" className="bad sm">{saveError}</p>}
          <button type="button" className="btn p" disabled={saving} onClick={() => void handleSave()}>
            {saving ? 'Đang lưu...' : 'Lưu thông tin'}
          </button>
        </section>

        <button type="button" className="btn d" onClick={onLogout}>Đăng xuất</button>

        {savedToast && <Toast variant="success" message={savedToast} onClose={() => setSavedToast('')} />}
      </div>
    </main>
  );
}
