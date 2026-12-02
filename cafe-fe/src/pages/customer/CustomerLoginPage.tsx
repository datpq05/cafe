import { useEffect, useState } from 'react';
import { useMutation } from '@tanstack/react-query';
import { zodResolver } from '@hookform/resolvers/zod';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { ConfirmDialog, Tabs } from '../../components/ui';
import { customerService } from '../../services/customer.service';
import { ApiRequestError } from '../../services/http';
import { useCustomerSession } from '../../stores/customerSession';
import type { CustomerLoginResponse, CustomerRegistrationRequest } from '../../types/customer';

const phoneSchema = z.string().regex(/^0\d{9}$/, 'Số điện thoại phải gồm 10 số và bắt đầu bằng 0.');
const codeSchema = z.string().regex(/^\d{6}$/, 'Mã xác nhận phải gồm 6 chữ số.');
const passwordSchema = z.string().min(8, 'Mật khẩu phải có ít nhất 8 ký tự.');
const schema = z.object({ phone: phoneSchema, fullName: z.string(), email: z.string(), password: z.string(), confirm: z.string(), code: z.string() });
type Fields = z.infer<typeof schema>;
type Mode = 'login' | 'register' | 'reset';

export function CustomerLoginPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { login, pendingFavoriteProductId, setPendingFavorite } = useCustomerSession();
  const [mode, setMode] = useState<Mode>('login');
  const [sent, setSent] = useState(false);
  const [maskedEmail, setMaskedEmail] = useState('');
  const [countdown, setCountdown] = useState(0);
  const [confirmReset, setConfirmReset] = useState(false);
  const [notice, setNotice] = useState('');
  const [registration, setRegistration] = useState<CustomerRegistrationRequest | null>(null);
  const formSchema = schema.superRefine((v, ctx) => {
    const check = (field: keyof Fields, result: z.ZodSafeParseResult<string>) => {
      if (!result.success) ctx.addIssue({ code: 'custom', path: [field], message: result.error.issues[0].message });
    };
    if (mode === 'login') {
      if (!v.password) ctx.addIssue({ code: 'custom', path: ['password'], message: 'Vui lòng nhập mật khẩu.' });
    } else if (mode === 'register' && !sent) {
      if (!v.fullName.trim()) ctx.addIssue({ code: 'custom', path: ['fullName'], message: 'Vui lòng nhập họ tên.' });
      check('email', z.email('Email không hợp lệ.').safeParse(v.email));
      check('password', passwordSchema.safeParse(v.password));
      if (v.confirm !== v.password) ctx.addIssue({ code: 'custom', path: ['confirm'], message: 'Mật khẩu nhập lại không khớp.' });
    } else if (sent) {
      check('code', codeSchema.safeParse(v.code));
      if (mode === 'reset') {
        check('password', passwordSchema.safeParse(v.password));
        if (v.confirm !== v.password) ctx.addIssue({ code: 'custom', path: ['confirm'], message: 'Mật khẩu nhập lại không khớp.' });
      }
    }
  });
  const { register, handleSubmit, formState: { errors }, getValues, clearErrors } = useForm<Fields>({ resolver: zodResolver(formSchema), defaultValues: { phone: '', fullName: '', email: '', password: '', confirm: '', code: '' } });
  useEffect(() => {
    if (!countdown) return;
    const timer = window.setTimeout(() => setCountdown(countdown - 1), 1000);
    return () => window.clearTimeout(timer);
  }, [countdown]);
  const finish = async (result: CustomerLoginResponse) => {
    login(result);
    if (pendingFavoriteProductId !== null) {
      try { await customerService.addFavorite(pendingFavoriteProductId); } finally { setPendingFavorite(null); }
    }
    const target = params.get('returnTo') || params.get('redirect') || '/';
    void navigate(target.startsWith('/') && !target.startsWith('//') ? target : '/', { replace: true });
  };
  const mutation = useMutation({
    mutationFn: async (v: Fields) => {
      if (mode === 'login') return customerService.loginWithPassword(v.phone, v.password);
      if (mode === 'register') {
        if (sent && registration) return customerService.verifyRegistration(registration.phone, registration.email, v.code);
        const payload = { phone: v.phone.trim(), fullName: v.fullName.trim(), email: v.email.trim(), password: v.password };
        const result = await customerService.register(payload);
        setRegistration(payload); setMaskedEmail(result.maskedEmail ?? ''); setSent(true); setCountdown(60);
      } else if (!sent) {
        await customerService.requestOtp(v.phone, 'RESET_PASSWORD'); setSent(true); setCountdown(60);
      } else {
        await customerService.resetPassword(v.phone, v.code, v.password);
        setConfirmReset(false); setNotice('Đã đặt lại mật khẩu. Vui lòng đăng nhập.'); setMode('login'); setSent(false);
      }
      return null;
    },
    onSuccess: async result => { if (result) await finish(result); },
  });
  const resend = useMutation({ mutationFn: async () => {
    if (mode === 'register' && registration) {
      const result = await customerService.register(registration); setMaskedEmail(result.maskedEmail ?? '');
    } else await customerService.requestOtp(getValues('phone'), 'RESET_PASSWORD');
    setCountdown(60);
  } });
  const changeMode = (next: Mode) => { setMode(next); setSent(false); setRegistration(null); setCountdown(0); setNotice(''); mutation.reset(); resend.reset(); clearErrors(); };
  const error = mutation.error ?? resend.error;
  const messages: Record<string, string> = {
    CUSTOMER_ALREADY_REGISTERED: 'Số điện thoại đã có tài khoản, hãy đăng nhập hoặc dùng Quên mật khẩu.',
    CUSTOMER_NEEDS_COUNTER: 'Nhờ quầy thêm email cho số điện thoại này để kích hoạt.',
    CUSTOMER_EMAIL_MISMATCH: 'Vui lòng dùng email đã đăng ký tại quầy hoặc nhờ quầy cập nhật.',
    EMAIL_IN_USE: 'Email đã được sử dụng bởi khách hàng khác.',
    EMAIL_SEND_FAILED: 'Chưa gửi được email, thử lại sau.',
  };
  const fieldError = (field: keyof Fields) => errors[field] && <span role="alert">{errors[field]?.message}</span>;
  return <main className="ph"><div className="scr" style={{ justifyContent: 'center', gap: 20 }}>
    <span className="serif b7">ARTISAN</span><h1>Đăng nhập khách hàng</h1>
    <Tabs activeId={mode} onChange={v => changeMode(v as Mode)} items={[{ id: 'login', label: 'Đăng nhập' }, { id: 'register', label: 'Đăng ký' }, { id: 'reset', label: 'Quên mật khẩu' }]} />
    <form className="col" noValidate onSubmit={handleSubmit(v => { if (mode === 'reset' && sent) setConfirmReset(true); else mutation.mutate(v); })}>
      <label className="f">Số điện thoại<input className="in" type="tel" autoComplete="tel" readOnly={sent} {...register('phone')} /></label>{fieldError('phone')}
      {mode === 'register' && !sent && <><label className="f">Họ tên<input className="in" {...register('fullName')} /></label>{fieldError('fullName')}<label className="f">Email<input className="in" type="email" {...register('email')} /></label>{fieldError('email')}</>}
      {sent && <><p className="mut">{mode === 'register' ? `Mã xác nhận đã gửi tới ${maskedEmail || 'email của bạn'}.` : 'Nếu tài khoản đủ điều kiện, mã đã được gửi tới email đã xác thực.'}</p><label className="f">Mã xác nhận<input className="in num" inputMode="numeric" autoComplete="one-time-code" maxLength={6} {...register('code')} /></label>{fieldError('code')}<button type="button" className="btn" disabled={countdown > 0 || resend.isPending} onClick={() => resend.mutate()}>{countdown ? `Gửi lại mã (${countdown}s)` : 'Gửi lại mã'}</button></>}
      {(mode === 'login' || (mode === 'register' && !sent) || (mode === 'reset' && sent)) && <><label className="f">{mode === 'reset' ? 'Mật khẩu mới' : 'Mật khẩu'}<input className="in" type="password" autoComplete={mode === 'login' ? 'current-password' : 'new-password'} {...register('password')} /></label>{fieldError('password')}</>}
      {((mode === 'register' && !sent) || (mode === 'reset' && sent)) && <><label className="f">Nhập lại mật khẩu<input className="in" type="password" autoComplete="new-password" {...register('confirm')} /></label>{fieldError('confirm')}</>}
      <button type="submit" className="btn a" disabled={mutation.isPending}>{mutation.isPending ? 'Đang xử lý...' : mode === 'login' ? 'Đăng nhập' : mode === 'register' ? sent ? 'Xác nhận đăng ký' : 'Đăng ký' : sent ? 'Đặt lại mật khẩu' : 'Gửi mã qua email'}</button>
    </form>
    {error && <div role="alert" className="bad">{error instanceof ApiRequestError ? messages[error.code] ?? error.message : 'Không thể thực hiện, vui lòng thử lại.'}{error instanceof ApiRequestError && error.code === 'CUSTOMER_ALREADY_REGISTERED' && <div className="row"><button type="button" className="btn" onClick={() => changeMode('login')}>Đăng nhập</button><button type="button" className="btn" onClick={() => changeMode('reset')}>Quên mật khẩu</button></div>}</div>}
    {notice && <p role="status">{notice}</p>}<hr className="hr" /><Link className="btn" to="/menu">Đặt món không cần tài khoản</Link>
    <ConfirmDialog open={confirmReset} title="Xác nhận đặt lại mật khẩu?" description="Mật khẩu cũ sẽ không còn hiệu lực." confirmLabel="Xác nhận" cancelLabel="Hủy" loading={mutation.isPending} onCancel={() => setConfirmReset(false)} onConfirm={() => mutation.mutate(getValues())} />
  </div></main>;
}
