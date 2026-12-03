import { useMutation } from '@tanstack/react-query';
import { zodResolver } from '@hookform/resolvers/zod';
import { useForm } from 'react-hook-form';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import { z } from 'zod';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';

const schema = z.object({
  phone: z.string().regex(/^0\d{9}$/, 'Số điện thoại phải gồm 10 số và bắt đầu bằng 0.'),
  password: z.string().min(8, 'Mật khẩu phải có ít nhất 8 ký tự.'),
  confirm: z.string(),
}).refine(v => v.password === v.confirm, { path: ['confirm'], message: 'Mật khẩu nhập lại không khớp.' });
type Fields = z.infer<typeof schema>;

export function ActivatePage() {
  const [params] = useSearchParams();
  const fragment = new URLSearchParams(useLocation().hash.slice(1));
  const phone = fragment.get('phone') ?? '';
  const token = fragment.get('token') ?? '';
  const navigate = useNavigate();
  const { login, pendingFavoriteProductId, setPendingFavorite } = useCustomerSession();
  const { register, handleSubmit, formState: { errors } } = useForm<Fields>({ resolver: zodResolver(schema), defaultValues: { phone, password: '', confirm: '' } });
  const activate = useMutation({ mutationFn: (v: Fields) => customerService.activateLink(v.phone, token, v.password), onSuccess: async result => {
    login(result);
    if (pendingFavoriteProductId !== null) {
      try { await customerService.addFavorite(pendingFavoriteProductId); } finally { setPendingFavorite(null); }
    }
    const target = params.get('returnTo') || params.get('redirect') || '/';
    void navigate(target.startsWith('/') && !target.startsWith('//') ? target : '/', { replace: true });
  } });
  return <main className="ph"><div className="scr" style={{ justifyContent: 'center', gap: 20 }}><span className="serif b7">ARTISAN</span><h1>Kích hoạt tài khoản</h1><p className="mut">Đặt mật khẩu để kích hoạt tài khoản.</p>
    {!/^[A-Za-z0-9_-]{43}$/.test(token) && <p role="alert">Liên kết không hợp lệ. Vui lòng yêu cầu liên kết mới tại quầy.</p>}
    <form className="col" onSubmit={handleSubmit(v => activate.mutate(v))}>
      <label className="f">Số điện thoại<input className="in" type="tel" autoComplete="tel" {...register('phone')} /></label>{errors.phone && <span role="alert">{errors.phone.message}</span>}
      <label className="f">Mật khẩu<input className="in" type="password" autoComplete="new-password" {...register('password')} /></label>{errors.password && <span role="alert">{errors.password.message}</span>}
      <label className="f">Nhập lại mật khẩu<input className="in" type="password" autoComplete="new-password" {...register('confirm')} /></label>{errors.confirm && <span role="alert">{errors.confirm.message}</span>}
      <button type="submit" className="btn a" disabled={activate.isPending || !/^[A-Za-z0-9_-]{43}$/.test(token)}>{activate.isPending ? 'Đang kích hoạt...' : 'Kích hoạt'}</button>
    </form>{activate.error && <p role="alert">{activate.error.message}</p>}<Link className="btn" to="/login">Đăng nhập</Link></div></main>;
}
