import { mockAuthService } from './auth.mock';
import { http } from './http';
import { loginResponse, type LoginRequest, type LoginResponse } from '../types/auth';

export interface AuthService {
  login(request: LoginRequest): Promise<LoginResponse>;
}
export const httpAuthService: AuthService = {
  async login(request) {
    const response = await http.post('/api/auth/login', request);
    return loginResponse.parse(response.data);
  },
};

export function selectAuthService(env: { DEV: boolean; VITE_USE_MOCK?: string }): AuthService {
  return env.DEV && env.VITE_USE_MOCK === 'true' ? mockAuthService : httpAuthService;
}

// Keep the mock module out of production bundles, regardless of the build environment flag.
export const authService = import.meta.env.DEV ? selectAuthService(import.meta.env) : httpAuthService;
