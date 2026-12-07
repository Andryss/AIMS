import { act, renderHook } from '@testing-library/react';
import { StrictMode } from 'react';
import * as api from '../api/client';
import { NotificationItem, NotificationListResponse } from '../types';
import { useNotifications } from './useNotifications';

jest.mock('../api/client');

const list = api.listNotifications as jest.MockedFunction<typeof api.listNotifications>;
const count = api.getUnreadNotificationsCount as jest.MockedFunction<typeof api.getUnreadNotificationsCount>;
const read = api.markNotificationRead as jest.MockedFunction<typeof api.markNotificationRead>;
const item = (id: number, alreadyRead = false): NotificationItem => ({
  id, message: `Событие ${id}`, read: alreadyRead, relatedEntities: ['INCIDENT:37'],
  createdAt: `2026-12-07T12:00:${String(id).padStart(2, '0')}Z`,
});
const page = (items: NotificationItem[], pageNumber = 0, size = 20): NotificationListResponse => ({
  items: items.slice(pageNumber * size, (pageNumber + 1) * size), page: pageNumber, size,
  totalElements: items.length, totalPages: Math.ceil(items.length / size),
});
function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((done) => { resolve = done; });
  return { promise, resolve };
}
async function tick(ms = 0) {
  await act(async () => { jest.advanceTimersByTime(ms); });
}

let serverItems: NotificationItem[];
let visibility: jest.SpyInstance;
beforeEach(() => {
  jest.useFakeTimers();
  jest.resetAllMocks();
  visibility = jest.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible');
  serverItems = [item(1)];
  list.mockImplementation(async (_token, n, size) => page(serverItems, n, size));
  count.mockImplementation(async () => ({ count: serverItems.filter((n) => !n.read).length }));
  read.mockImplementation(async (_token, id) => {
    serverItems = serverItems.map((n) => n.id === id ? { ...n, read: true } : n);
  });
});
afterEach(() => { jest.useRealTimers(); jest.restoreAllMocks(); });

it('loads the initial list and count without announcing historical notifications', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  expect(result.current.items.map((n) => n.id)).toEqual([1]);
  expect(result.current.unreadCount).toBe(1);
  expect(result.current.arrivals).toEqual([]);
  expect(result.current.loading).toBe(false);
});

it('announces an arrival after five seconds without opening the panel', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  serverItems = [item(2), item(1)];
  await tick(4999);
  expect(result.current.arrivals).toEqual([]);
  await tick(1);
  expect(result.current.arrivals.map((n) => n.id)).toEqual([2]);
  expect(result.current.unreadCount).toBe(2);
});

it('detects a new ID even when reading an old notification keeps the unread count unchanged', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  serverItems = [item(2), item(1, true)];
  await tick(5000);
  expect(result.current.unreadCount).toBe(1);
  expect(result.current.arrivals.map((n) => n.id)).toEqual([2]);
});

it('does not reannounce a dismissed arrival or mark it read', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  serverItems = [item(2), item(1)];
  await tick(5000);
  act(() => result.current.dismissArrival(2));
  await tick(5000);
  expect(result.current.arrivals).toEqual([]);
  expect(result.current.unreadCount).toBe(2);
  expect(read).not.toHaveBeenCalled();
});

it('collects arrivals beyond the first twenty results in oldest-first order', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  serverItems = Array.from({ length: 26 }, (_, n) => item(26 - n));
  await tick(5000);
  expect(result.current.arrivals.map((n) => n.id)).toEqual(Array.from({ length: 25 }, (_, n) => n + 2));
  expect(result.current.items).toHaveLength(26);
  expect(result.current.unreadCount).toBe(26);
  act(() => result.current.arrivals.forEach((n) => result.current.dismissArrival(n.id)));
  await tick(5000);
  expect(result.current.items.some((n) => n.id === 2)).toBe(true);
  await act(async () => result.current.markRead(2));
  expect(result.current.items.find((n) => n.id === 2)?.read).toBe(true);
  expect(result.current.unreadCount).toBe(25);
});

it('preserves oldest-first arrival ordering under React StrictMode', async () => {
  const { result } = renderHook(() => useNotifications('token'), { wrapper: StrictMode });
  await tick();
  serverItems = [item(3), item(2), item(1)];
  await tick(5000);
  expect(result.current.arrivals.map((n) => n.id)).toEqual([2, 3]);
});

it('does not release the refresh lock while another GET is pending after a partial failure', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  const pending = deferred<NotificationListResponse>();
  list.mockReturnValueOnce(pending.promise);
  count.mockRejectedValueOnce(new Error('Count unavailable'));
  await tick(5000);
  await tick(10000);
  expect(list).toHaveBeenCalledTimes(2);
  serverItems = [item(2), item(1)];
  await act(async () => pending.resolve(page(serverItems)));
  await tick(5000);
  expect(result.current.arrivals.map((n) => n.id)).toEqual([2]);
});

it.each(['hidden', 'logout'])('does not request another page after %s during a refresh', async (mode) => {
  const { rerender } = renderHook(({ token }) => useNotifications(token), {
    initialProps: { token: 'token' as string | null },
  });
  await tick();
  const pending = deferred<NotificationListResponse>();
  list.mockReturnValueOnce(pending.promise);
  serverItems = Array.from({ length: 26 }, (_, n) => item(26 - n));
  await tick(5000);
  if (mode === 'hidden') {
    visibility.mockReturnValue('hidden');
    act(() => document.dispatchEvent(new Event('visibilitychange')));
  } else { rerender({ token: null }); }
  await act(async () => pending.resolve(page(serverItems)));
  expect(list).toHaveBeenCalledTimes(2);
});

it('queues an immediate fresh request when returning while an old request is still in flight', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  const pending = deferred<NotificationListResponse>();
  list.mockReturnValueOnce(pending.promise);
  await tick(5000);
  visibility.mockReturnValue('hidden');
  act(() => document.dispatchEvent(new Event('visibilitychange')));
  serverItems = [item(2), item(1)];
  visibility.mockReturnValue('visible');
  act(() => document.dispatchEvent(new Event('visibilitychange')));
  await act(async () => pending.resolve(page([item(1)])));
  await tick();
  expect(result.current.arrivals.map((n) => n.id)).toEqual([2]);
});

it('does not decrement twice when polling observes a read before the PATCH response arrives', async () => {
  serverItems = [item(2), item(1)];
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  const pending = deferred<void>();
  read.mockImplementationOnce(async () => {
    serverItems = [item(2, true), item(1)];
    await pending.promise;
  });
  await act(async () => { void result.current.markRead(2); });
  await tick(5000);
  expect(result.current.unreadCount).toBe(1);
  list.mockRejectedValueOnce(new Error('Refresh unavailable'));
  await act(async () => pending.resolve());
  expect(result.current.unreadCount).toBe(1);
  expect(result.current.items.find((n) => n.id === 2)?.read).toBe(true);
});

it('allows only one refresh in flight and resumes polling when it completes', async () => {
  const pending = deferred<NotificationListResponse>();
  list.mockReturnValueOnce(pending.promise);
  const { result } = renderHook(() => useNotifications('token'));
  await tick(15000);
  expect(list).toHaveBeenCalledTimes(1);
  await act(async () => pending.resolve(page([item(1)])));
  serverItems = [item(2), item(1)];
  await tick(5000);
  expect(result.current.arrivals.map((n) => n.id)).toEqual([2]);
});

it('keeps the previous data during a network failure and announces missed arrivals after recovery', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  list.mockRejectedValueOnce(new Error('Network unavailable'));
  serverItems = [item(2), item(1)];
  await tick(5000);
  expect(result.current.items.map((n) => n.id)).toEqual([1]);
  expect(result.current.unreadCount).toBe(1);
  expect(result.current.arrivals).toEqual([]);
  await tick(5000);
  expect(result.current.arrivals.map((n) => n.id)).toEqual([2]);
  expect(result.current.error).toBeNull();
});

it('pauses polling while hidden and refreshes immediately on return', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  visibility.mockReturnValue('hidden');
  act(() => document.dispatchEvent(new Event('visibilitychange')));
  serverItems = [item(2), item(1)];
  await tick(20000);
  expect(list).toHaveBeenCalledTimes(1);
  visibility.mockReturnValue('visible');
  act(() => document.dispatchEvent(new Event('visibilitychange')));
  await tick();
  expect(result.current.arrivals.map((n) => n.id)).toEqual([2]);
});

it('does not lose an arrival when a pending response completes in a hidden tab', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  const pending = deferred<NotificationListResponse>();
  list.mockReturnValueOnce(pending.promise);
  await tick(5000);
  visibility.mockReturnValue('hidden');
  act(() => document.dispatchEvent(new Event('visibilitychange')));
  serverItems = [item(2), item(1)];
  await act(async () => pending.resolve(page(serverItems)));
  expect(result.current.arrivals).toEqual([]);
  visibility.mockReturnValue('visible');
  act(() => document.dispatchEvent(new Event('visibilitychange')));
  await tick();
  expect(result.current.arrivals.map((n) => n.id)).toEqual([2]);
});

it('updates shared read state and removes a toast when its notification is read', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  serverItems = [item(2), item(1)];
  await tick(5000);
  await act(async () => result.current.markRead(2));
  expect(result.current.items.find((n) => n.id === 2)?.read).toBe(true);
  expect(result.current.arrivals).toEqual([]);
  expect(result.current.unreadCount).toBe(1);
});

it('does not let a stale refresh revert a successful read or lose concurrent arrivals', async () => {
  serverItems = [item(2), item(1)];
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  const pending = deferred<NotificationListResponse>();
  list.mockReturnValueOnce(pending.promise);
  serverItems = [item(3), item(2), item(1)];
  await tick(5000);
  await act(async () => { void result.current.markRead(2); });
  await act(async () => pending.resolve(page([item(3), item(2), item(1)])));
  await tick();
  expect(result.current.items.find((n) => n.id === 2)?.read).toBe(true);
  expect(result.current.arrivals.map((n) => n.id)).toEqual([3]);
  expect(result.current.unreadCount).toBe(2);
});

it('keeps a failed read unread and exposes the action error', async () => {
  const { result } = renderHook(() => useNotifications('token'));
  await tick();
  read.mockRejectedValueOnce(new Error('Read failed'));
  await act(async () => result.current.markRead(1));
  expect(result.current.items[0]?.read).toBe(false);
  expect(result.current.unreadCount).toBe(1);
  expect(result.current.error).toBe('Read failed');
});

it('ignores a delayed response from a previous session', async () => {
  const pending = deferred<NotificationListResponse>();
  list.mockReturnValueOnce(pending.promise);
  const { result, rerender } = renderHook(({ token }) => useNotifications(token), {
    initialProps: { token: 'old-token' as string | null },
  });
  serverItems = [item(9)];
  rerender({ token: 'new-token' });
  await tick();
  await act(async () => pending.resolve(page([item(5)])));
  expect(result.current.items.map((n) => n.id)).toEqual([9]);
  expect(result.current.arrivals).toEqual([]);
  rerender({ token: null });
  expect(result.current.items).toEqual([]);
  expect(result.current.unreadCount).toBe(0);
  const calls = list.mock.calls.length;
  await tick(10000);
  expect(list).toHaveBeenCalledTimes(calls);
});
