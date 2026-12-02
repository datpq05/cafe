import { describe, expect, it, vi } from 'vitest';
import type { Client, IFrame, IMessage, StompHeaders, StompSubscription } from '@stomp/stompjs';
import {
  REALTIME_TOPICS,
  createStompRealtimeClient,
  parseRealtimeSignal,
  resolveWsBrokerUrl,
  type RealtimeConnectionState,
  type StompClientAdapter,
} from './realtime';

class FakeStompClient implements StompClientAdapter {
  brokerURL: string | undefined = undefined;
  reconnectDelay = 0;
  heartbeatIncoming = 0;
  heartbeatOutgoing = 0;
  connectHeaders: StompHeaders = {};
  active = false;
  beforeConnect: (client: Client) => void | Promise<void> = () => {};
  onConnect: (frame: IFrame) => void = () => {};
  onDisconnect: (frame: IFrame) => void = () => {};
  onWebSocketClose: (evt: CloseEvent) => void = () => {};
  onStompError: (frame: IFrame) => void = () => {};

  readonly subscriptions = new Map<string, (message: IMessage) => void>();
  readonly unsubscribedTopics: string[] = [];
  activateCount = 0;
  deactivateCount = 0;

  async activate(): Promise<void> {
    this.activateCount += 1;
    this.active = true;
    await this.beforeConnect({} as Client);
    this.onConnect({} as IFrame);
  }

  async deactivate(): Promise<void> {
    this.deactivateCount += 1;
    this.active = false;
    this.subscriptions.clear();
    this.onDisconnect({} as IFrame);
  }

  subscribe(destination: string, callback: (message: IMessage) => void): StompSubscription {
    this.subscriptions.set(destination, callback);
    return {
      id: `sub-${destination}`,
      unsubscribe: () => {
        this.subscriptions.delete(destination);
        this.unsubscribedTopics.push(destination);
      },
    };
  }

  emitMessage(destination: string, body: string): void {
    const cb = this.subscriptions.get(destination);
    if (!cb) return;
    cb({ body } as IMessage);
  }

  simulateDropAndReconnect(): void {
    this.subscriptions.clear();
    this.onWebSocketClose({} as CloseEvent);
    void this.beforeConnect({} as Client);
    this.onConnect({} as IFrame);
  }
}

describe('services/realtime', () => {
  it('exposes the exact ROADMAP section 4 channels', () => {
    expect(REALTIME_TOPICS.PUBLIC_QUEUE).toBe('/topic/public/queue');
    expect(REALTIME_TOPICS.STAFF_ORDERS).toBe('/topic/staff/orders');
    expect(REALTIME_TOPICS.STAFF_KITCHEN).toBe('/topic/staff/kitchen');
    expect(REALTIME_TOPICS.STAFF_TABLES).toBe('/topic/staff/tables');
    expect(REALTIME_TOPICS.STAFF_PAYMENTS).toBe('/topic/staff/payments');
    expect(REALTIME_TOPICS.USER_ORDERS).toBe('/user/queue/orders');
  });

  it('derives WebSocket broker URL from VITE_API_URL or current origin', () => {
    expect(resolveWsBrokerUrl('http://localhost:8080')).toBe('ws://localhost:8080/ws');
    expect(resolveWsBrokerUrl('https://cafe.example.com/')).toBe('wss://cafe.example.com/ws');
    expect(resolveWsBrokerUrl(undefined)).toBe('ws://localhost:3000/ws');
  });

  it('parses only id/code and status from payloads, stripping extra details', () => {
    const parsed = parseRealtimeSignal(
      REALTIME_TOPICS.STAFF_ORDERS,
      JSON.stringify({ id: 42, status: 'PREPARING', totalAmount: 95000, items: ['a'] })
    );
    expect(parsed).toEqual({
      id: '42',
      status: 'PREPARING',
      topic: '/topic/staff/orders',
    });

    expect(
      parseRealtimeSignal(
        REALTIME_TOPICS.PUBLIC_QUEUE,
        JSON.stringify({ code: 'A102', status: 'READY' })
      )
    ).toEqual({
      id: 'A102',
      status: 'READY',
      topic: '/topic/public/queue',
    });

    expect(
      parseRealtimeSignal(
        REALTIME_TOPICS.STAFF_PAYMENTS,
        JSON.stringify({ id: 0, status: 'PAID' })
      )
    ).toEqual({
      id: '0',
      status: 'PAID',
      topic: '/topic/staff/payments',
    });

    expect(parseRealtimeSignal(REALTIME_TOPICS.STAFF_ORDERS, 'not-json')).toBeNull();
    expect(
      parseRealtimeSignal(REALTIME_TOPICS.STAFF_ORDERS, JSON.stringify({ id: 1 }))
    ).toBeNull();
    expect(
      parseRealtimeSignal(REALTIME_TOPICS.STAFF_ORDERS, JSON.stringify({ status: 'READY' }))
    ).toBeNull();
    expect(
      parseRealtimeSignal(REALTIME_TOPICS.STAFF_ORDERS, JSON.stringify({ id: '   ', status: 'READY' }))
    ).toBeNull();
    expect(
      parseRealtimeSignal(REALTIME_TOPICS.STAFF_ORDERS, JSON.stringify({ id: true, status: 'READY' }))
    ).toBeNull();
    expect(
      parseRealtimeSignal(REALTIME_TOPICS.STAFF_ORDERS, JSON.stringify({ id: {}, status: 'READY' }))
    ).toBeNull();
    expect(
      parseRealtimeSignal(REALTIME_TOPICS.STAFF_ORDERS, '{"id":1e400,"status":"X"}')
    ).toBeNull();
  });

  it('configures reconnectDelay, Bearer header, subscribes topics, and strips payloads', async () => {
    const fake = new FakeStompClient();
    const client = createStompRealtimeClient({
      brokerURL: 'ws://localhost:8080/ws',
      reconnectDelayMs: 4000,
      getToken: () => 'jwt-staff-token',
      clientFactory: () => fake,
    });

    const received: Array<{ id: string; status: string; topic: string }> = [];
    const unsubscribe = client.subscribe(REALTIME_TOPICS.STAFF_ORDERS, (signal) => {
      received.push(signal);
    });

    client.connect();
    await Promise.resolve();

    expect(fake.brokerURL).toBe('ws://localhost:8080/ws');
    expect(fake.reconnectDelay).toBe(4000);
    expect(fake.connectHeaders.Authorization).toBe('Bearer jwt-staff-token');
    expect(fake.subscriptions.has(REALTIME_TOPICS.STAFF_ORDERS)).toBe(true);

    fake.emitMessage(
      REALTIME_TOPICS.STAFF_ORDERS,
      JSON.stringify({ id: 'ord-9', status: 'READY', customerPhone: '0900000000' })
    );

    expect(received).toEqual([
      { id: 'ord-9', status: 'READY', topic: '/topic/staff/orders' },
    ]);

    unsubscribe();
    expect(fake.unsubscribedTopics).toContain('/topic/staff/orders');
  });

  it('automatically resubscribes and notifies onReconnect after connection drops', async () => {
    const fake = new FakeStompClient();
    const states: RealtimeConnectionState[] = [];
    const onReconnect = vi.fn();

    const client = createStompRealtimeClient({
      brokerURL: 'ws://localhost:8080/ws',
      clientFactory: () => fake,
    });

    client.onStateChange((s) => states.push(s));
    client.onReconnect(onReconnect);

    const handler = vi.fn();
    client.subscribe(REALTIME_TOPICS.STAFF_KITCHEN, handler);

    client.connect();
    await Promise.resolve();

    expect(client.getState()).toBe('connected');
    expect(onReconnect).not.toHaveBeenCalled();

    fake.simulateDropAndReconnect();

    expect(states).toContain('reconnecting');
    expect(client.getState()).toBe('connected');
    expect(onReconnect).toHaveBeenCalledTimes(1);
    expect(fake.subscriptions.has(REALTIME_TOPICS.STAFF_KITCHEN)).toBe(true);

    fake.emitMessage(
      REALTIME_TOPICS.STAFF_KITCHEN,
      JSON.stringify({ id: 77, status: 'PREPARING' })
    );
    expect(handler).toHaveBeenCalledWith({
      id: '77',
      status: 'PREPARING',
      topic: '/topic/staff/kitchen',
    });

    await client.disconnect();
    expect(client.getState()).toBe('disconnected');
  });

  it('refreshes or clears Authorization header when token changes or is removed before reconnect', async () => {
    const fake = new FakeStompClient();
    let token: string | null = 'token-1';

    const client = createStompRealtimeClient({
      brokerURL: 'ws://localhost:8080/ws',
      getToken: () => token,
      clientFactory: () => fake,
    });

    client.connect();
    await Promise.resolve();
    expect(fake.connectHeaders).toEqual({ Authorization: 'Bearer token-1' });

    token = 'token-2';
    fake.simulateDropAndReconnect();
    await Promise.resolve();
    expect(fake.connectHeaders).toEqual({ Authorization: 'Bearer token-2' });

    token = null;
    fake.simulateDropAndReconnect();
    await Promise.resolve();
    expect(fake.connectHeaders).toEqual({});
  });

  it('keeps STOMP subscription active until the last listener on the same topic unsubscribes', async () => {
    const fake = new FakeStompClient();
    const client = createStompRealtimeClient({
      brokerURL: 'ws://localhost:8080/ws',
      clientFactory: () => fake,
    });

    const listener1 = vi.fn();
    const listener2 = vi.fn();

    client.connect();
    await Promise.resolve();

    const unsub1 = client.subscribe(REALTIME_TOPICS.STAFF_ORDERS, listener1);
    const unsub2 = client.subscribe(REALTIME_TOPICS.STAFF_ORDERS, listener2);

    fake.emitMessage(
      REALTIME_TOPICS.STAFF_ORDERS,
      JSON.stringify({ id: 'o1', status: 'CONFIRMED' })
    );
    expect(listener1).toHaveBeenCalledTimes(1);
    expect(listener2).toHaveBeenCalledTimes(1);

    unsub1();
    expect(fake.subscriptions.has(REALTIME_TOPICS.STAFF_ORDERS)).toBe(true);
    expect(fake.unsubscribedTopics).toHaveLength(0);

    fake.emitMessage(
      REALTIME_TOPICS.STAFF_ORDERS,
      JSON.stringify({ id: 'o2', status: 'READY' })
    );
    expect(listener1).toHaveBeenCalledTimes(1);
    expect(listener2).toHaveBeenCalledTimes(2);

    unsub2();
    expect(fake.subscriptions.has(REALTIME_TOPICS.STAFF_ORDERS)).toBe(false);
    expect(fake.unsubscribedTopics).toEqual([REALTIME_TOPICS.STAFF_ORDERS]);
  });
});
