import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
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
    queryKey: ['customer-me', session?.customer.id],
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
  const [birthday, setBirthday] = useState(profile.birthday ?? '');
  const [invoiceEmail, setInvoiceEmail] = useState(profile.invoiceEmail ?? '');
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [passwordError, setPasswordError] = useState('');
  const qc = useQueryClient();
  const passwordMutation = useMutation({
    mutationFn: () => customerService.changePassword(currentPassword || undefined, newPassword),
    onSuccess: async () => {
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setPasswordError('');
      setSavedToast('Đã đổi mật khẩu');
      await qc.invalidateQueries({ queryKey: ['customer-me'] });
    },
    onError: (err) => setPasswordError(err instanceof Error ? err.message : 'Không đổi được mật khẩu.'),
  });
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
        avatarUrl: profile.avatarUrl,
        birthday: birthday || null,
        address: address.trim() || null,
        taxCode: taxCode.trim() || null,
        companyName: companyName.trim() || null,
        invoiceEmail: invoiceEmail.trim(),
      });
      onUpdated(updated);
      await qc.invalidateQueries({ queryKey: ['customer-me'] });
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
        <Link className="opt" to="/notifications"><b>Thông báo{profile.unreadNotificationCount != null ? ` (${profile.unreadNotificationCount} chưa đọc)` : ''}</b><span className="mut">›</span></Link>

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
            Ngày sinh
            <input className="in" type="date" value={birthday} onChange={(e) => setBirthday(e.target.value)} />
          </label>
          <h3>Thông tin xuất hóa đơn mặc định</h3>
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
          <label className="f">
            Email hóa đơn
            <input className="in" type="email" maxLength={254} value={invoiceEmail} onChange={(e) => setInvoiceEmail(e.target.value)} />
          </label>
          {saveError && <p role="alert" className="bad sm">{saveError}</p>}
          <button type="button" className="btn p" disabled={saving} onClick={() => void handleSave()}>
            {saving ? 'Đang lưu...' : 'Lưu thông tin'}
          </button>
        </section>
        <section className="card col">
          <h2>{profile.hasPassword ? 'Đổi mật khẩu' : 'Đặt mật khẩu'}</h2>
          {profile.hasPassword && <label className="f">Mật khẩu hiện tại<input className="in" type="password" autoComplete="current-password" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} /></label>}
          <label className="f">Mật khẩu mới<input className="in" type="password" autoComplete="new-password" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} /></label>
          <label className="f">Xác nhận mật khẩu mới<input className="in" type="password" autoComplete="new-password" value={confirmPassword} onChange={(e) => setConfirmPassword(e.target.value)} /></label>
          {passwordError && <p role="alert">{passwordError}</p>}
          <button type="button" className="btn" disabled={passwordMutation.isPending} onClick={() => {
            if (newPassword.length < 8) setPasswordError('Mật khẩu tối thiểu 8 ký tự.');
            else if (newPassword !== confirmPassword) setPasswordError('Mật khẩu xác nhận không khớp.');
            else if (profile.hasPassword && !currentPassword) setPasswordError('Vui lòng nhập mật khẩu hiện tại.');
            else { setPasswordError(''); passwordMutation.mutate(); }
          }}>Lưu mật khẩu</button>
        </section>

        <button type="button" className="btn d" onClick={onLogout}>Đăng xuất</button>

        {savedToast && <Toast variant="success" message={savedToast} onClose={() => setSavedToast('')} />}
      </div>
    </main>
  );
}
