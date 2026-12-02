import { matchPath, Navigate, useSearchParams } from 'react-router';
import { useForm } from 'react-hook-form';
import { posPages, adminPages } from '../../app/navigation';
import { LOGIN_COVER_URL } from '../../app/brand';
import { imageUrl } from '../../utils/image';
import { useLogin } from '../../hooks/useLogin';
import { useSession } from '../../stores/session';
import type { LoginRequest } from '../../types/auth';

export function LoginPage() {
  const { register, handleSubmit } = useForm<LoginRequest>();
  const { login, pending, message } = useLogin();
  const session = useSession(state => state.session);
  const [params] = useSearchParams();
  if (session) {
    const landing = [...posPages, ...adminPages].find(page => session.employee.permissions.includes(page.permission));
    const returnTo = params.get('returnTo') ?? '';
    const pathname = returnTo.split(/[?#]/)[0];
    const internal = pathname.startsWith('/') && !pathname.startsWith('//')
      && !/[\\\s]/.test(pathname) && new URL(pathname, window.location.origin).pathname === pathname
      && !matchPath('/pos/login', pathname);
    return <Navigate replace to={internal ? returnTo : landing?.path ?? '/me'} />;
  }
  return (
    <div className="ui" style={{ minHeight: '100vh', display: 'flex', flexWrap: 'wrap' }}>
      {/* Ảnh chỉ để trang trí nên đặt làm nền; lớp phủ tối giữ chữ trắng đủ tương phản */}
      <section style={{
        flex: '1 1 420px', minHeight: 260, color: 'var(--color-text-on-dark)', padding: 56,
        display: 'flex', flexDirection: 'column', justifyContent: 'space-between', gap: 32,
        backgroundColor: 'var(--color-dark)',
        backgroundImage: `linear-gradient(180deg, color-mix(in srgb, var(--color-dark) 55%, transparent) 0%, color-mix(in srgb, var(--color-dark) 25%, transparent) 45%, color-mix(in srgb, var(--color-dark) 85%, transparent) 100%), url("${imageUrl(LOGIN_COVER_URL, { w: 1200, h: 1600 })}")`,
        backgroundSize: 'cover', backgroundPosition: 'center',
      }}>
        <span className="serif" style={{ fontSize: 28, letterSpacing: 4, fontWeight: 700 }}>ARTISAN</span>
        <div className="col g6">
          <p className="serif" style={{ fontSize: 26, lineHeight: 1.25, fontWeight: 700, maxWidth: 420 }}>Mỗi ly cà phê, một ca làm trọn vẹn.</p>
          <p style={{ color: 'var(--color-text-on-dark-muted)' }}>Hệ thống quản lý quán cà phê</p>
        </div>
      </section>
      <section style={{ flex: '1 1 420px', padding: 56, display: 'flex', flexDirection: 'column', justifyContent: 'center' }}>
        <form className="col" style={{ maxWidth: 420, width: '100%' }}
          onSubmit={handleSubmit(values => login({ ...values, username: values.username.trim() }))}>
          <h1>Đăng nhập nhân viên</h1>
          <label className="f">Tên đăng nhập
            <input className="in" autoComplete="username" required maxLength={100} {...register('username')} />
          </label>
          <label className="f">Mật khẩu
            <input className="in" type="password" autoComplete="current-password" required maxLength={72} {...register('password')} />
          </label>
          {message && <p role="alert" className="bad">{message}</p>}
          <button type="submit" className="btn p" disabled={pending}>{pending ? 'Đang đăng nhập...' : 'Đăng nhập'}</button>
        </form>
      </section>
    </div>
  );
}
