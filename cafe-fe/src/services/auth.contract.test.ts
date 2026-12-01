import { beforeEach, describe, expect, it } from 'vitest';
import { http, HttpResponse } from 'msw';
import { server } from '../test/msw';
import { loginResponse } from '../types/auth';
import { httpAuthService, selectAuthService } from './auth.service';
import { mockAuthService } from './auth.mock';

const credentials = { username: 'demo.pos', password: crypto.randomUUID() };

describe.each([
  { name: 'HTTP', service: httpAuthService },
  { name: 'mock', service: mockAuthService },
])('hợp đồng AuthService: $name', ({ service, name }) => {
  beforeEach(() => {
    if (name !== 'HTTP') return;
    server.use(http.post<never, typeof credentials>('*/api/auth/login', async ({ request }) => {
      const body = await request.json();
      if (body.username === 'demo.locked') {
        return HttpResponse.json({ code: 'LOGIN_LOCKED' }, { status: 423 });
      }
      if (body.username !== credentials.username || body.password !== credentials.password) {
        return HttpResponse.json({ code: 'UNAUTHENTICATED' }, { status: 401 });
      }
      return HttpResponse.json({ accessToken: 'opaque', expiresAt: '2099-01-01T00:00:00Z', employee: {
        id: 1, code: 'NV1', fullName: 'Thu ngân mẫu', position: 'Thu ngân', permissions: ['ORDER_CREATE'],
      } });
    }));
  });
  it('trả token còn hạn, thông tin nhân viên và quyền', async () => {
    const result = loginResponse.parse(await service.login(credentials));
    expect(Date.parse(result.expiresAt)).toBeGreaterThan(Date.now());
    expect(result.employee.permissions).toContain('ORDER_CREATE');
  });
  it.each([
    ['unknown', 401, 'UNAUTHENTICATED'], ['demo.locked', 423, 'LOGIN_LOCKED'],
  ])('từ chối tài khoản %s', async (username, status, code) => {
    await expect(service.login({ ...credentials, username: String(username) })).rejects.toMatchObject({ status, code });
  });
});

it.each([
  [true, 'true', mockAuthService], [true, 'false', httpAuthService],
  [true, undefined, httpAuthService], [false, 'true', httpAuthService],
] as const)('chọn service theo DEV=%s, VITE_USE_MOCK=%s', (DEV, VITE_USE_MOCK, expected) => {
  expect(selectAuthService({ DEV, VITE_USE_MOCK })).toBe(expected);
});
