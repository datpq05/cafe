import { beforeEach, describe, expect, it, vi } from 'vitest';
import { delay, http as mswHttp, HttpResponse } from 'msw';
import { server } from '../test/msw';
import { createIdempotencyKey } from '../utils/idempotency';
import {
  AUTH_TOKEN_STORAGE_KEY,
  ApiRequestError,
  configureHttpAuth,
  createHttpClient,
  resolveApiBaseUrl,
} from './http';

const TEST_BASE_URL = '';

describe('services/http', () => {
  beforeEach(() => {
    window.sessionStorage.clear();
    window.localStorage.clear();
    configureHttpAuth({});
  });

  it('prefixes requests with configured baseURL and supports custom auth hooks', async () => {
    let seenUrl = '';
    let seenAuth: string | null = null;
    server.use(
      mswHttp.get(`${window.location.origin}/v1/api/menu`, ({ request }) => {
        seenUrl = request.url;
        seenAuth = request.headers.get('authorization');
        return HttpResponse.json({ ok: true });
      })
    );

    configureHttpAuth({ getToken: () => 'custom-hook-token' });
    const client = createHttpClient({ baseURL: `${window.location.origin}/v1` });
    await client.get('/api/menu');

    expect(seenUrl).toBe(`${window.location.origin}/v1/api/menu`);
    expect(seenAuth).toBe('Bearer custom-hook-token');
  });

  it('resolves base URL from env value without trailing slash', () => {
    expect(resolveApiBaseUrl('https://cafe.example.com/')).toBe('https://cafe.example.com');
    expect(resolveApiBaseUrl('  http://localhost:8080  ')).toBe('http://localhost:8080');
    expect(resolveApiBaseUrl(undefined)).toBe('');
    expect(resolveApiBaseUrl('   ')).toBe('');
  });

  it('attaches Bearer token from sessionStorage when present', async () => {
    let seenAuth: string | null = null;
    server.use(
      mswHttp.get(`${TEST_BASE_URL}/api/menu`, ({ request }) => {
        seenAuth = request.headers.get('authorization');
        return HttpResponse.json({ items: [] });
      })
    );

    const client = createHttpClient({ baseURL: TEST_BASE_URL });

    await client.get('/api/menu');
    expect(seenAuth).toBeNull();

    window.sessionStorage.setItem(AUTH_TOKEN_STORAGE_KEY, 'staff-jwt-123');
    await client.get('/api/menu');
    expect(seenAuth).toBe('Bearer staff-jwt-123');
  });

  it('preserves server ApiError {code, message, fields} for 400/403/404/409/423', async () => {
    const client = createHttpClient({ baseURL: TEST_BASE_URL });

    const cases = [
      {
        status: 400,
        body: {
          code: 'INVALID_INPUT',
          message: 'Dữ liệu chưa hợp lệ',
          fields: { phone: 'Số điện thoại không đúng' },
        },
      },
      {
        status: 403,
        body: { code: 'PERMISSION_DENIED', message: 'Không có quyền thực hiện', fields: {} },
      },
      {
        status: 404,
        body: { code: 'ORDER_NOT_FOUND', message: 'Không tìm thấy đơn', fields: {} },
      },
      {
        status: 409,
        body: { code: 'PRICE_CHANGED', message: 'Giá món vừa cập nhật', fields: {} },
      },
      {
        status: 423,
        body: { code: 'PIN_LOCKED', message: 'Tài khoản bị khóa 5 phút', fields: {} },
      },
    ];

    for (const testCase of cases) {
      server.use(
        mswHttp.post(`${TEST_BASE_URL}/api/test-status`, () =>
          HttpResponse.json(testCase.body, { status: testCase.status })
        )
      );

      await expect(client.post('/api/test-status')).rejects.toMatchObject({
        name: 'ApiRequestError',
        status: testCase.status,
        code: testCase.body.code,
        message: testCase.body.message,
        fields: testCase.body.fields,
        isNetworkError: false,
      });
    }
  });

  it('maps 400/401/403/404/409/423 and HTML gateway error bodies to default ApiError', async () => {
    const client = createHttpClient({ baseURL: TEST_BASE_URL });
    const statuses: Array<[number, string]> = [
      [400, 'INVALID_INPUT'],
      [401, 'UNAUTHENTICATED'],
      [403, 'PERMISSION_DENIED'],
      [404, 'NOT_FOUND'],
      [409, 'CONFLICT'],
      [423, 'LOCKED'],
    ];

    for (const [status, expectedCode] of statuses) {
      server.use(
        mswHttp.get(`${TEST_BASE_URL}/api/empty-error`, () => new HttpResponse(null, { status }))
      );

      let caught: unknown;
      try {
        await client.get('/api/empty-error');
      } catch (err) {
        caught = err;
      }

      expect(caught).toBeInstanceOf(ApiRequestError);
      const apiErr = caught as ApiRequestError;
      expect(apiErr.status).toBe(status);
      expect(apiErr.code).toBe(expectedCode);
      expect(apiErr.message.length).toBeGreaterThan(0);
      expect(apiErr.fields).toEqual({});
    }

    server.use(
      mswHttp.get(
        `${TEST_BASE_URL}/api/html-error`,
        () =>
          new HttpResponse('<html><body><h1>502 Bad Gateway</h1></body></html>', {
            status: 502,
            headers: { 'Content-Type': 'text/html' },
          })
      )
    );

    await expect(client.get('/api/html-error')).rejects.toMatchObject({
      name: 'ApiRequestError',
      status: 502,
      code: 'SERVER_ERROR',
      fields: {},
    });
  });

  it('clears session token and preserves cart on 401 only when request token matches current token', async () => {
    const onUnauthorized = vi.fn();
    configureHttpAuth({ onUnauthorized });
    window.sessionStorage.setItem(AUTH_TOKEN_STORAGE_KEY, 'expired-token');
    window.sessionStorage.setItem('artisan.cart', JSON.stringify([{ productId: 'p1', qty: 2 }]));

    server.use(
      mswHttp.get(`${TEST_BASE_URL}/api/pos/orders`, () =>
        HttpResponse.json(
          { code: 'UNAUTHENTICATED', message: 'Phiên hết hạn', fields: {} },
          { status: 401 }
        )
      )
    );

    const client = createHttpClient({ baseURL: TEST_BASE_URL });
    await expect(client.get('/api/pos/orders')).rejects.toMatchObject({
      status: 401,
      code: 'UNAUTHENTICATED',
    });

    expect(window.sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBeNull();
    expect(window.sessionStorage.getItem('artisan.cart')).toBe(
      JSON.stringify([{ productId: 'p1', qty: 2 }])
    );
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });

  it('does NOT clear newer session token when an older request fails with 401', async () => {
    const onUnauthorized = vi.fn();
    configureHttpAuth({ onUnauthorized });
    window.sessionStorage.setItem(AUTH_TOKEN_STORAGE_KEY, 'token-old');

    server.use(
      mswHttp.get(`${TEST_BASE_URL}/api/pos/orders`, async () => {
        // Token rotated while request was in flight
        window.sessionStorage.setItem(AUTH_TOKEN_STORAGE_KEY, 'token-new');
        return HttpResponse.json(
          { code: 'UNAUTHENTICATED', message: 'Phiên cũ hết hạn', fields: {} },
          { status: 401 }
        );
      })
    );

    const client = createHttpClient({ baseURL: TEST_BASE_URL });
    await expect(client.get('/api/pos/orders')).rejects.toMatchObject({
      status: 401,
      code: 'UNAUTHENTICATED',
    });

    expect(window.sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBe('token-new');
    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('keeps the exact same caller-created Idempotency-Key when retrying after network failure', async () => {
    const seenKeys: Array<string | null> = [];
    let attempt = 0;

    server.use(
      mswHttp.post(`${TEST_BASE_URL}/api/pos/orders`, ({ request }) => {
        attempt += 1;
        seenKeys.push(request.headers.get('idempotency-key'));
        if (attempt === 1) {
          return HttpResponse.error();
        }
        return HttpResponse.json({ id: 'order-1' });
      })
    );

    const client = createHttpClient({ baseURL: TEST_BASE_URL });
    const intentKey = createIdempotencyKey();

    await expect(
      client.post('/api/pos/orders', { tableId: 1 }, { idempotencyKey: intentKey })
    ).rejects.toMatchObject({
      code: 'NETWORK_ERROR',
      isNetworkError: true,
    });

    const retryRes = await client.post(
      '/api/pos/orders',
      { tableId: 1 },
      { idempotencyKey: intentKey }
    );
    expect(retryRes.data).toEqual({ id: 'order-1' });
    expect(seenKeys).toEqual([intentKey, intentKey]);
  });

  it('rejects malformed Idempotency-Key before sending request', async () => {
    const client = createHttpClient({ baseURL: TEST_BASE_URL });
    await expect(
      client.post('/api/pos/orders', {}, { idempotencyKey: 'bad-key' })
    ).rejects.toThrow(RangeError);
    await expect(
      client.post('/api/pos/orders', {}, { idempotencyKey: '' })
    ).rejects.toThrow(RangeError);
  });

  it('distinguishes ABORTED, TIMEOUT, and NETWORK_ERROR', async () => {
    server.use(
      mswHttp.get(`${TEST_BASE_URL}/api/slow-abort`, async () => {
        await delay(100);
        return HttpResponse.json({ ok: true });
      }),
      mswHttp.post(`${TEST_BASE_URL}/api/slow-timeout`, async () => {
        await delay(100);
        return HttpResponse.json({ ok: true });
      }),
      mswHttp.post(`${TEST_BASE_URL}/api/offline`, () => HttpResponse.error())
    );

    const fastTimeoutClient = createHttpClient({ baseURL: TEST_BASE_URL, timeoutMs: 20 });

    const controller = new AbortController();
    const abortedPromise = fastTimeoutClient.get('/api/slow-abort', {
      signal: controller.signal,
    });
    controller.abort();

    await expect(abortedPromise).rejects.toMatchObject({
      name: 'ApiRequestError',
      status: 0,
      code: 'ABORTED',
      message: '',
      isAborted: true,
      isTimeout: false,
      isNetworkError: false,
    });

    await expect(fastTimeoutClient.post('/api/slow-timeout', {})).rejects.toMatchObject({
      name: 'ApiRequestError',
      status: 0,
      code: 'TIMEOUT',
      message: 'Quá thời gian chờ phản hồi, chưa rõ đã lưu hay chưa, hãy kiểm tra lại trước khi thử',
      isAborted: false,
      isTimeout: true,
      isNetworkError: false,
    });

    await expect(fastTimeoutClient.post('/api/offline', {})).rejects.toMatchObject({
      name: 'ApiRequestError',
      status: 0,
      code: 'NETWORK_ERROR',
      message:
        'Mất kết nối. Chưa rõ thao tác đã được lưu hay chưa, hãy kiểm tra lại trước khi thử lại.',
      isAborted: false,
      isTimeout: false,
      isNetworkError: true,
    });
  });

  it.each(['get', 'head'])('uses the read-only network error message for %s', async (method) => {
    server.use(mswHttp.all(`${TEST_BASE_URL}/api/offline`, () => HttpResponse.error()));
    const client = createHttpClient({ baseURL: TEST_BASE_URL });

    await expect(client.request({ method, url: '/api/offline' })).rejects.toMatchObject({
      code: 'NETWORK_ERROR',
      message: 'Không kết nối được máy chủ. Hãy kiểm tra mạng và thử lại.',
      isNetworkError: true,
    });
  });
});
