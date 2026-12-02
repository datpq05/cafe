import axios, { type AxiosError, type AxiosInstance, type AxiosRequestConfig } from 'axios';
import type { ApiError } from '../types/api';
import { resolveIdempotencyKey } from '../utils/idempotency';

export const AUTH_TOKEN_STORAGE_KEY = 'artisan.auth.token';

declare module 'axios' {
  interface AxiosRequestConfig {
    /** Explicit UUID `Idempotency-Key` created once per intent by caller and preserved on retry. */
    idempotencyKey?: string;
  }
}

export interface HttpAuthHooks {
  getToken?: () => string | null;
  clearToken?: () => void;
  onUnauthorized?: () => void;
}

export interface CreateHttpClientOptions {
  baseURL?: string;
  timeoutMs?: number;
}

const DEFAULT_STATUS_ERRORS: Record<number, { code: string; message: string }> = {
  400: { code: 'INVALID_INPUT', message: 'Dữ liệu không hợp lệ' },
  401: { code: 'UNAUTHENTICATED', message: 'Phiên đăng nhập đã hết hạn hoặc chưa đăng nhập' },
  403: { code: 'PERMISSION_DENIED', message: 'Bạn không có quyền thực hiện thao tác này' },
  404: { code: 'NOT_FOUND', message: 'Không tìm thấy dữ liệu yêu cầu' },
  409: { code: 'CONFLICT', message: 'Thao tác trái với quy tắc hiện tại' },
  423: { code: 'LOCKED', message: 'Tài khoản hoặc thao tác đang tạm bị khóa' },
};

function defaultGetToken(): string | null {
  if (typeof window === 'undefined') return null;
  try {
    return window.sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

function defaultClearToken(): void {
  if (typeof window === 'undefined') return;
  try {
    window.sessionStorage.removeItem(AUTH_TOKEN_STORAGE_KEY);
  } catch {
    // Ignore storage access errors in restricted contexts
  }
}

let authHooks: HttpAuthHooks = {};
const requestTokens = new WeakMap<object, string | null>();

/**
 * Registers auth hooks (e.g. from `stores/session.ts`) so HTTP requests
 * attach the active Bearer token and clear session state on 401 responses.
 */
export function configureHttpAuth(hooks: HttpAuthHooks): void {
  authHooks = hooks;
}

export function resolveApiBaseUrl(rawUrl: string | undefined = import.meta.env.VITE_API_URL): string {
  const trimmed = rawUrl?.trim() ?? '';
  return trimmed.replace(/\/+$/, '');
}

export class ApiRequestError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fields: Record<string, string>;
  readonly isNetworkError: boolean;
  readonly isTimeout: boolean;
  readonly isAborted: boolean;

  constructor(params: {
    status: number;
    code: string;
    message: string;
    fields?: Record<string, string>;
    isNetworkError?: boolean;
    isTimeout?: boolean;
    isAborted?: boolean;
  }) {
    super(params.message);
    this.name = 'ApiRequestError';
    this.status = params.status;
    this.code = params.code;
    this.fields = params.fields ?? {};
    this.isNetworkError = params.isNetworkError ?? false;
    this.isTimeout = params.isTimeout ?? false;
    this.isAborted = params.isAborted ?? false;
  }

  toApiError(): ApiError {
    return {
      code: this.code,
      message: this.message,
      fields: this.fields,
    };
  }
}

function isPlainRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function normalizeFields(raw: unknown): Record<string, string> {
  if (!isPlainRecord(raw)) return {};
  const result: Record<string, string> = {};
  for (const [key, val] of Object.entries(raw)) {
    if (typeof val === 'string') {
      result[key] = val;
    } else if (val !== undefined && val !== null) {
      result[key] = String(val);
    }
  }
  return result;
}

function getRequestToken(config: AxiosRequestConfig | undefined): string | null {
  if (!config) return null;
  if (requestTokens.has(config)) {
    return requestTokens.get(config) ?? null;
  }
  const header = config.headers?.Authorization ?? config.headers?.authorization;
  if (typeof header === 'string' && header.startsWith('Bearer ')) {
    return header.slice('Bearer '.length);
  }
  return null;
}

function mapAxiosError(error: AxiosError<unknown>): ApiRequestError {
  if (axios.isCancel(error) || error.code === 'ERR_CANCELED') {
    return new ApiRequestError({
      status: 0,
      code: 'ABORTED',
      message: '',
      isAborted: true,
    });
  }

  if (error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT') {
    return new ApiRequestError({
      status: 0,
      code: 'TIMEOUT',
      message: 'Quá thời gian chờ phản hồi, chưa rõ đã lưu hay chưa, hãy kiểm tra lại trước khi thử',
      isTimeout: true,
    });
  }

  if (!error.response) {
    const method = error.config?.method?.toUpperCase();
    const isReadRequest = method === 'GET' || method === 'HEAD';
    return new ApiRequestError({
      status: 0,
      code: 'NETWORK_ERROR',
      message: isReadRequest
        ? 'Không kết nối được máy chủ. Hãy kiểm tra mạng và thử lại.'
        : 'Mất kết nối. Chưa rõ thao tác đã được lưu hay chưa, hãy kiểm tra lại trước khi thử lại.',
      isNetworkError: true,
    });
  }

  const { status, data } = error.response;
  const fallback =
    DEFAULT_STATUS_ERRORS[status] ??
    (status >= 500
      ? { code: 'SERVER_ERROR', message: 'Hệ thống đang gặp sự cố, vui lòng thử lại' }
      : { code: 'REQUEST_ERROR', message: 'Yêu cầu không thành công' });

  if (isPlainRecord(data)) {
    const code = typeof data.code === 'string' && data.code.trim() !== '' ? data.code : fallback.code;
    const message =
      typeof data.message === 'string' && data.message.trim() !== ''
        ? data.message
        : fallback.message;
    const fields = normalizeFields(data.fields);
    return new ApiRequestError({ status, code, message, fields });
  }

  return new ApiRequestError({
    status,
    code: fallback.code,
    message: fallback.message,
  });
}

function applyIdempotencyHeader(config: AxiosRequestConfig): void {
  const existingHeader = config.headers?.['Idempotency-Key'] ?? config.headers?.['idempotency-key'];

  if (config.idempotencyKey !== undefined) {
    const resolved = resolveIdempotencyKey(config.idempotencyKey);
    config.headers = config.headers ?? {};
    config.headers['Idempotency-Key'] = resolved;
    return;
  }

  if (typeof existingHeader === 'string') {
    const resolved = resolveIdempotencyKey(existingHeader);
    config.headers = config.headers ?? {};
    config.headers['Idempotency-Key'] = resolved;
  }
}

export function createHttpClient(options: CreateHttpClientOptions = {}): AxiosInstance {
  const client = axios.create({
    baseURL: options.baseURL ?? resolveApiBaseUrl(),
    timeout: options.timeoutMs ?? 15000,
    headers: {
      Accept: 'application/json',
    },
  });

  client.interceptors.request.use((config) => {
    const explicitAuth = config.headers.Authorization ?? config.headers.authorization;
    let tokenForRequest: string | null = null;

    if (typeof explicitAuth === 'string' && explicitAuth.startsWith('Bearer ')) {
      tokenForRequest = explicitAuth.slice('Bearer '.length);
    } else {
      const token = (authHooks.getToken ?? defaultGetToken)();
      if (token && !explicitAuth) {
        config.headers.Authorization = `Bearer ${token}`;
        tokenForRequest = token;
      }
    }

    requestTokens.set(config, tokenForRequest);
    applyIdempotencyHeader(config);
    return config;
  });

  client.interceptors.response.use(
    (response) => response,
    (error: unknown) => {
      if (axios.isAxiosError(error)) {
        const mapped = mapAxiosError(error);
        if (mapped.status === 401) {
          const requestToken = getRequestToken(error.config);
          const currentToken = (authHooks.getToken ?? defaultGetToken)();
          if (requestToken !== null && currentToken !== null && requestToken === currentToken) {
            (authHooks.clearToken ?? defaultClearToken)();
            authHooks.onUnauthorized?.();
          }
        }
        return Promise.reject(mapped);
      }
      return Promise.reject(error);
    }
  );

  return client;
}

export const http = createHttpClient();
