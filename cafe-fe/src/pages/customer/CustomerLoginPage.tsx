import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { Tabs, Toast } from '../../components/ui';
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
    <main className="ph">
      <div className="scr" style={{ justifyContent: 'center', gap: 20 }}>
        <span className="serif b7" style={{ fontSize: 26, letterSpacing: 3 }}>ARTISAN</span>
        <h1>Đăng nhập khách hàng</h1>
        <Tabs
          activeId={mode}
          onChange={(v) => { setMode(v as 'otp' | 'password'); setErrorMsg(''); }}
          items={[
            { id: 'otp', label: 'Đăng nhập bằng OTP' },
            { id: 'password', label: 'Bằng mật khẩu' },
          ]}
        />
        <label className="f">
          Số điện thoại
          <input className="in num" inputMode="tel" value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="0901234567" />
        </label>
        {mode === 'otp' ? (
          <>
            <div className="row">
              <button type="button" className="btn" disabled={loading || countdown > 0} onClick={() => void handleRequestOtp()}>
                {countdown > 0 ? `Gửi lại (${countdown}s)` : otpSent ? 'Gửi lại OTP' : 'Gửi mã OTP'}
              </button>
              {otpSent && <span className="mut sm">Mã có hiệu lực trong 5 phút</span>}
            </div>
            {otpSent && (
              <>
                <label className="f">
                  Mã OTP
                  <input className="in num" inputMode="numeric" value={otp} onChange={(e) => setOtp(e.target.value)} placeholder="6 chữ số" style={{ fontSize: 22, letterSpacing: 8 }} />
                </label>
                <label className="f">
                  Họ tên (nếu là khách mới)
                  <input className="in" value={fullName} onChange={(e) => setFullName(e.target.value)} />
                </label>
                <button type="button" className="btn p" disabled={loading} onClick={() => void handleVerifyOtp()}>
                  {loading ? 'Đang xác nhận...' : 'Xác nhận OTP'}
                </button>
              </>
            )}
          </>
        ) : (
          <>
            <label className="f">
              Mật khẩu
              <input className="in" type="password" value={password} onChange={(e) => setPassword(e.target.value)} />
            </label>
            <button type="button" className="btn p" disabled={loading} onClick={() => void handlePasswordLogin()}>
              {loading ? 'Đang đăng nhập...' : 'Đăng nhập'}
            </button>
          </>
        )}
        {errorMsg && <p role="alert" className="bad b7">{errorMsg}</p>}
        {notice && <Toast variant="info" message={notice} onClose={() => setNotice('')} />}
        <hr className="hr" />
        <Link className="btn" to="/menu">Đặt món không cần tài khoản</Link>
      </div>
    </main>
  );
}
