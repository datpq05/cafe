import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { Button, Card, Input, Tabs, Toast } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';

export function CustomerLoginPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const redirect = params.get('redirect') || '/';
  const { login, pendingFavoriteProductId, setPendingFavorite } = useCustomerSession();

  const [mode, setMode] = useState<'otp' | 'password'>('otp');
  const [phone, setPhone] = useState('');
  const [fullName, setFullName] = useState('');
  const [otp, setOtp] = useState('');
  const [password, setPassword] = useState('');
  const [otpSent, setOtpSent] = useState(false);
  const [countdown, setCountdown] = useState(0);
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [notice, setNotice] = useState('');

  useEffect(() => {
    if (countdown <= 0) return;
    const timer = window.setInterval(() => {
      setCountdown((prev) => (prev > 0 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [countdown]);

  async function finishLogin(res: Awaited<ReturnType<typeof customerService.loginWithPassword>>) {
    login(res);
    if (pendingFavoriteProductId !== null) {
      try {
        await customerService.addFavorite(pendingFavoriteProductId);
      } finally {
        setPendingFavorite(null);
      }
    }
    void navigate(redirect, { replace: true });
  }

  async function handleRequestOtp() {
    if (!phone.trim()) {
      setErrorMsg('Vui lòng nhập số điện thoại.');
      return;
    }
    setLoading(true);
    setErrorMsg('');
    try {
      const res = await customerService.requestOtp(phone, 'LOGIN');
      setOtpSent(true);
      setCountdown(res.expiresInSeconds > 0 ? Math.min(res.expiresInSeconds, 60) : 60);
      setNotice('Đã gửi mã OTP (xem log máy chủ ở môi trường dev).');
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Không gửi được mã OTP.');
    } finally {
      setLoading(false);
    }
  }

  async function handleVerifyOtp() {
    if (!phone.trim() || !otp.trim()) {
      setErrorMsg('Nhập số điện thoại và mã OTP.');
      return;
    }
    setLoading(true);
    setErrorMsg('');
    try {
      const res = await customerService.verifyOtp(phone, otp, fullName);
      await finishLogin(res);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Mã OTP không đúng hoặc đã hết hạn.');
    } finally {
      setLoading(false);
    }
  }

  async function handlePasswordLogin() {
    if (!phone.trim() || !password) {
      setErrorMsg('Nhập số điện thoại và mật khẩu.');
      return;
    }
    setLoading(true);
    setErrorMsg('');
    try {
      const res = await customerService.loginWithPassword(phone, password);
      await finishLogin(res);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Số điện thoại hoặc mật khẩu không đúng.');
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="mx-auto grid max-w-md gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Đăng nhập khách hàng</h1>
      <Tabs
        activeId={mode}
        onChange={(v) => { setMode(v as 'otp' | 'password'); setErrorMsg(''); }}
        items={[
          { id: 'otp', label: 'Đăng nhập bằng OTP' },
          { id: 'password', label: 'Bằng mật khẩu' },
        ]}
      />
      <Card>
        <div className="grid gap-3">
          <Input label="Số điện thoại" value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="0901234567" />
          {mode === 'otp' ? (
            <>
              <div className="flex items-center gap-2">
                <Button variant="secondary" disabled={loading || countdown > 0} onClick={() => void handleRequestOtp()}>
                  {countdown > 0 ? `Gửi lại (${countdown}s)` : otpSent ? 'Gửi lại OTP' : 'Gửi mã OTP'}
                </Button>
                {otpSent && <span className="text-xs text-[var(--color-muted)]">Mã có hiệu lực trong 5 phút</span>}
              </div>
              {otpSent && (
                <>
                  <Input label="Mã OTP" value={otp} onChange={(e) => setOtp(e.target.value)} placeholder="6 chữ số" />
                  <Input label="Họ tên (nếu là khách mới)" value={fullName} onChange={(e) => setFullName(e.target.value)} />
                  <Button variant="primary" disabled={loading} onClick={() => void handleVerifyOtp()}>
                    {loading ? 'Đang xác nhận...' : 'Xác nhận OTP'}
                  </Button>
                </>
              )}
            </>
          ) : (
            <>
              <Input label="Mật khẩu" type="password" value={password} onChange={(e) => setPassword(e.target.value)} />
              <Button variant="primary" disabled={loading} onClick={() => void handlePasswordLogin()}>
                {loading ? 'Đang đăng nhập...' : 'Đăng nhập'}
              </Button>
            </>
          )}
          {errorMsg && <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">{errorMsg}</p>}
          {notice && <Toast variant="info" message={notice} onClose={() => setNotice('')} />}
        </div>
      </Card>
    </main>
  );
}
