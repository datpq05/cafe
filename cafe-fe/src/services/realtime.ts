import {
  Client,
  type StompSubscription,
} from '@stomp/stompjs';
import { AUTH_TOKEN_STORAGE_KEY } from './http';

/**
 * STOMP channels defined in `specs/ROADMAP.md` section 4.
 */
export const REALTIME_TOPICS = {
  PUBLIC_QUEUE: '/topic/public/queue',
  STAFF_ORDERS: '/topic/staff/orders',
  STAFF_KITCHEN: '/topic/staff/kitchen',
  STAFF_TABLES: '/topic/staff/tables',
  STAFF_PAYMENTS: '/topic/staff/payments',
  USER_ORDERS: '/user/queue/orders',
} as const;

export type RealtimeTopic = (typeof REALTIME_TOPICS)[keyof typeof REALTIME_TOPICS];

/**
 * Minimal realtime signal: only identifier and status; clients fetch full details via API.
 */
export interface RealtimeSignal {
  id: string;
  status: string;
  topic: string;
}

export type RealtimeConnectionState =
  | 'idle'
  | 'connecting'
  | 'connected'
  | 'reconnecting'
  | 'disconnected';

/**
 * Transport-agnostic listen-only realtime abstraction (STOMP, WebSocket, or SSE).
 */
export interface RealtimeClient {
  connect: () => void;
  disconnect: () => Promise<void>;
  subscribe: (topic: string, handler: (signal: RealtimeSignal) => void) => () => void;
  onReconnect: (handler: () => void) => () => void;
  onStateChange: (handler: (state: RealtimeConnectionState) => void) => () => void;
  getState: () => RealtimeConnectionState;
}

export type StompClientAdapter = Pick<
  Client,
  | 'brokerURL'
  | 'reconnectDelay'
  | 'heartbeatIncoming'
  | 'heartbeatOutgoing'
  | 'connectHeaders'
  | 'active'
  | 'beforeConnect'
  | 'onConnect'
  | 'onDisconnect'
  | 'onWebSocketClose'
  | 'onStompError'
  | 'activate'
  | 'deactivate'
  | 'subscribe'
>;

export interface CreateStompRealtimeOptions {
  brokerURL?: string;
  reconnectDelayMs?: number;
  getToken?: () => string | null;
  clientFactory?: () => StompClientAdapter;
}

function defaultGetToken(): string | null {
  if (typeof window === 'undefined') return null;
  try {
    return window.sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

export function resolveWsBrokerUrl(
  rawApiUrl: string | undefined = import.meta.env.VITE_API_URL
): string {
  const trimmed = rawApiUrl?.trim().replace(/\/+$/, '') ?? '';
  if (trimmed) {
    if (trimmed.startsWith('https://')) {
      return `wss://${trimmed.slice('https://'.length)}/ws`;
    }
    if (trimmed.startsWith('http://')) {
      return `ws://${trimmed.slice('http://'.length)}/ws`;
    }
    if (trimmed.startsWith('ws://') || trimmed.startsWith('wss://')) {
      return `${trimmed}/ws`;
    }
  }
  if (typeof window !== 'undefined' && window.location?.host) {
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    return `${protocol}//${window.location.host}/ws`;
  }
  return 'ws://localhost/ws';
}

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function normalizeSignalId(rawId: unknown): string | null {
  if (typeof rawId === 'string') {
    const trimmed = rawId.trim();
    return trimmed === '' ? null : trimmed;
  }
  if (typeof rawId === 'number' && Number.isFinite(rawId)) {
    return String(rawId);
  }
  return null;
}

/**
 * Extracts only identifier (`id`/`code`) and `status` from a broker message body.
 * Returns `null` when the payload is malformed or missing required fields.
 */
export function parseRealtimeSignal(topic: string, rawBody: string): RealtimeSignal | null {
  if (!rawBody) return null;
  let parsed: unknown;
  try {
    parsed = JSON.parse(rawBody);
  } catch {
    return null;
  }

  if (!isPlainObject(parsed)) return null;

  const rawId = parsed.id ?? parsed.orderId ?? parsed.tableId ?? parsed.paymentId ?? parsed.code;
  const rawStatus = parsed.status;

  const id = normalizeSignalId(rawId);
  if (id === null || typeof rawStatus !== 'string') {
    return null;
  }

  const status = rawStatus.trim();
  if (status === '') {
    return null;
  }

  return { id, status, topic };
}

/**
 * Creates a listen-only STOMP realtime client with automatic reconnect and resubscription.
 */
export function createStompRealtimeClient(
  options: CreateStompRealtimeOptions = {}
): RealtimeClient {
  const client: StompClientAdapter = options.clientFactory
    ? options.clientFactory()
    : new Client();

  client.brokerURL = options.brokerURL ?? resolveWsBrokerUrl();
  client.reconnectDelay = options.reconnectDelayMs ?? 3000;
  client.heartbeatIncoming = 10000;
  client.heartbeatOutgoing = 10000;

  const topicHandlers = new Map<string, Set<(signal: RealtimeSignal) => void>>();
  const activeSubscriptions = new Map<string, StompSubscription>();
  const reconnectHandlers = new Set<() => void>();
  const stateHandlers = new Set<(state: RealtimeConnectionState) => void>();

  let state: RealtimeConnectionState = 'idle';
  let hasConnectedOnce = false;
  let manualDisconnect = false;

  function setState(next: RealtimeConnectionState): void {
    if (state === next) return;
    state = next;
    for (const handler of stateHandlers) {
      handler(next);
    }
  }

  function ensureStompSubscription(topic: string): void {
    if (state !== 'connected' || activeSubscriptions.has(topic)) {
      return;
    }
    const sub = client.subscribe(topic, (message) => {
      const signal = parseRealtimeSignal(topic, message.body);
      if (!signal) return;
      const handlers = topicHandlers.get(topic);
      if (!handlers) return;
      for (const handler of handlers) {
        handler(signal);
      }
    });
    activeSubscriptions.set(topic, sub);
  }

  client.beforeConnect = () => {
    const token = (options.getToken ?? defaultGetToken)();
    client.connectHeaders = token ? { Authorization: `Bearer ${token}` } : {};
  };

  client.onConnect = () => {
    const isReconnect = hasConnectedOnce;
    hasConnectedOnce = true;
    manualDisconnect = false;
    activeSubscriptions.clear();
    setState('connected');

    for (const topic of topicHandlers.keys()) {
      ensureStompSubscription(topic);
    }

    if (isReconnect) {
      for (const handler of reconnectHandlers) {
        handler();
      }
    }
  };

  client.onWebSocketClose = () => {
    activeSubscriptions.clear();
    if (!manualDisconnect && client.active) {
      setState('reconnecting');
    }
  };

  client.onStompError = () => {
    if (!manualDisconnect && client.active) {
      setState('reconnecting');
    }
  };

  client.onDisconnect = () => {
    activeSubscriptions.clear();
    setState('disconnected');
  };

  return {
    connect() {
      manualDisconnect = false;
      if (state === 'connected' || state === 'connecting') {
        return;
      }
      setState('connecting');
      void client.activate();
    },

    async disconnect() {
      manualDisconnect = true;
      hasConnectedOnce = false;
      for (const sub of activeSubscriptions.values()) {
        sub.unsubscribe();
      }
      activeSubscriptions.clear();
      await client.deactivate();
      setState('disconnected');
    },

    subscribe(topic, handler) {
      let handlers = topicHandlers.get(topic);
      if (!handlers) {
        handlers = new Set();
        topicHandlers.set(topic, handlers);
      }
      handlers.add(handler);
      ensureStompSubscription(topic);

      return () => {
        const current = topicHandlers.get(topic);
        if (!current) return;
        current.delete(handler);
        if (current.size === 0) {
          topicHandlers.delete(topic);
          const sub = activeSubscriptions.get(topic);
          if (sub) {
            sub.unsubscribe();
            activeSubscriptions.delete(topic);
          }
        }
      };
    },

    onReconnect(handler) {
      reconnectHandlers.add(handler);
      return () => {
        reconnectHandlers.delete(handler);
      };
    },

    onStateChange(handler) {
      stateHandlers.add(handler);
      return () => {
        stateHandlers.delete(handler);
      };
    },

    getState() {
      return state;
    },
  };
}

export const realtime = createStompRealtimeClient();
