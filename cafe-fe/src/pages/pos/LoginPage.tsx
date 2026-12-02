import { matchPath, Navigate, useSearchParams } from 'react-router';
import { useForm } from 'react-hook-form';
import { posPages, adminPages } from '../../app/navigation';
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
      <section style={{ flex: '1 1 420px', background: 'var(--color-dark)', color: 'var(--color-text-on-dark)', padding: 56, display: 'flex', flexDirection: 'column', justifyContent: 'space-between', gap: 32 }}>
        <span className="serif" style={{ fontSize: 28, letterSpacing: 4, fontWeight: 700 }}>ARTISAN</span>
        <p>Hệ thống quản lý quán cà phê</p>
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
