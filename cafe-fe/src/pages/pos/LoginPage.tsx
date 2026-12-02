import { matchPath, Navigate, useSearchParams } from 'react-router';
import { useForm } from 'react-hook-form';
import { Button, Input } from '../../components/ui';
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
  return <main className="min-h-screen grid place-items-center p-4">
    <form className="grid w-full max-w-md gap-4 rounded-[var(--radius-card)] bg-[var(--color-card)] p-8 shadow-lg"
      onSubmit={handleSubmit(values => login({ ...values, username: values.username.trim() }))}>
      <span className="font-serif font-bold tracking-widest">ARTISAN</span>
      <h1>Đăng nhập nhân viên</h1>
      <Input label="Tên đăng nhập" autoComplete="username" required maxLength={100} {...register('username')} />
      <Input label="Mật khẩu" type="password" autoComplete="current-password" required maxLength={72} {...register('password')} />
      {message && <p role="alert" className="text-[var(--color-danger)]">{message}</p>}
      <Button variant="primary" type="submit" loading={pending}>Đăng nhập</Button>
    </form>
  </main>;
}
