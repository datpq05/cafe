import type { AuthService } from './auth.service';
import { ApiRequestError } from './http';

// Mock-only accounts: any nonblank demo password; no stored credentials.
export const mockAuthService: AuthService = {
  async login({ username, password }) {
    if (username === 'demo.locked') {
      throw new ApiRequestError({ status: 423, code: 'LOGIN_LOCKED', message: 'Tài khoản tạm khóa, thử lại sau.' });
    }
    if (username !== 'demo.pos' || !password.trim()) {
      throw new ApiRequestError({ status: 401, code: 'UNAUTHENTICATED', message: 'Tên đăng nhập hoặc mật khẩu không đúng.' });
    }
    return {
      accessToken: `mock-${crypto.randomUUID()}`,
      expiresAt: new Date(Date.now() + 3600_000).toISOString(),
      employee: {
        id: 1, code: 'DEMO', fullName: 'Nhân viên mẫu', position: 'Thu ngân',
        permissions: ['ORDER_CREATE', 'ORDER_PAYMENT', 'CASH_SHIFT'],
      },
    };
  },
};
