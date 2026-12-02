import { useMutation } from '@tanstack/react-query';
import { authService } from '../services/auth.service';
import { ApiRequestError } from '../services/http';
import { useSession } from '../stores/session';

function loginMessage(error: Error) {
  if (!(error instanceof ApiRequestError)) return 'Không thể đăng nhập. Vui lòng thử lại.';
  if (error.status === 401) return 'Tên đăng nhập hoặc mật khẩu không đúng.';
  if (error.status === 423) return 'Tài khoản tạm khóa, thử lại sau.';
  return error.message;
}
export function useLogin() {
  const start = useSession(state => state.start);
  const mutation = useMutation({ mutationFn: authService.login, onSuccess: start, retry: false, networkMode: 'always', gcTime: 0 });
  return { login: mutation.mutate, pending: mutation.isPending, message: mutation.error && loginMessage(mutation.error) };
}
