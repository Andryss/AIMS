import { useCallback, useEffect, useRef, useState } from 'react';
import * as api from '../api/client';
import { NotificationItem } from '../types';

export interface NotificationsState {
  items: NotificationItem[];
  unreadCount: number;
  arrivals: NotificationItem[];
  loading: boolean;
  error: string | null;
  markingIds: number[];
  refresh(): Promise<void>;
  markRead(id: number): Promise<void>;
  dismissArrival(id: number): void;
}

interface Snapshot {
  token: string | null;
  items: NotificationItem[];
  unreadCount: number;
  arrivals: NotificationItem[];
  loading: boolean;
  loadError: string | null;
  actionError: string | null;
  markingIds: number[];
}

const emptySnapshot = (token: string | null): Snapshot => ({
  token, items: [], unreadCount: 0, arrivals: [], loading: Boolean(token),
  loadError: null, actionError: null, markingIds: [],
});

type Controller = Pick<NotificationsState, 'refresh' | 'markRead' | 'dismissArrival'> & { token: string };

export function useNotifications(token: string | null): NotificationsState {
  const [snapshot, setSnapshot] = useState<Snapshot>(() => emptySnapshot(token));
  const controller = useRef<Controller | null>(null);

  useEffect(() => {
    setSnapshot(emptySnapshot(token));
    if (!token) { return; }
    let active = true;
    let initialized = false;
    let revision = 0;
    let inFlight: Promise<void> | null = null;
    let refreshAgain = false;
    let timer: ReturnType<typeof setInterval> | undefined;
    const seen = new Set<number>();
    const locallyRead = new Set<number>();
    const marking = new Set<number>();
    const knownItems = new Map<number, NotificationItem>();
    const visible = () => document.visibilityState !== 'hidden';
    const update = (change: (previous: Snapshot) => Snapshot) => {
      if (active) { setSnapshot((previous) => previous.token === token ? change(previous) : previous); }
    };

    const refresh = (): Promise<void> => {
      if (!active || !visible()) { return Promise.resolve(); }
      if (inFlight) { return inFlight; }
      refreshAgain = false;
      const requestRevision = revision;
      const run = async () => {
        try {
          const [listResult, countResult] = await Promise.allSettled([
            api.listNotifications(token, 0, 20), api.getUnreadNotificationsCount(token),
          ]);
          if (!active || !visible()) { return; }
          if (listResult.status === 'rejected') { throw listResult.reason; }
          if (countResult.status === 'rejected') { throw countResult.reason; }
          const first = listResult.value;
          const unread = countResult.value;
          const fetched = [...first.items];
          let current = first;
          // Read through a burst of arrivals until the previously observed boundary.
          while (initialized && !current.items.some((n) => seen.has(n.id))
            && current.items.length > 0 && current.page + 1 < current.totalPages) {
            if (!active || !visible()) { return; }
            current = await api.listNotifications(token, current.page + 1, 20);
            if (!active || !visible()) { return; }
            fetched.push(...current.items);
          }
          // Do not consume IDs while hidden: the next visible refresh must still announce them.
          if (!active || !visible()) { return; }
          const arrivals: NotificationItem[] = [];
          fetched.forEach((entry) => {
            const n = locallyRead.has(entry.id) ? { ...entry, read: true } : entry;
            knownItems.set(n.id, n);
            if (initialized && !seen.has(n.id) && !n.read) { arrivals.push(n); }
            seen.add(n.id);
          });
          initialized = true;
          const oldestFirst = arrivals.reverse();
          const fetchedIds = new Set(fetched.map((n) => n.id));
          update((previous) => ({
            ...previous,
            items: [...fetched.map((n) => knownItems.get(n.id)!),
              ...previous.items.filter((n) => !fetchedIds.has(n.id))],
            unreadCount: requestRevision === revision ? unread.count : previous.unreadCount,
            arrivals: [...previous.arrivals.filter((n) => !knownItems.get(n.id)?.read), ...oldestFirst],
            loading: false, loadError: null,
          }));
        } catch (err) {
          update((previous) => ({ ...previous, loading: false,
            loadError: err instanceof Error ? err.message : 'Не удалось загрузить уведомления' }));
        } finally {
          inFlight = null;
          if (refreshAgain && active && visible()) {
            refreshAgain = false;
            void refresh();
          }
        }
      };
      inFlight = run();
      return inFlight;
    };

    const markRead = async (id: number) => {
      if (!active || knownItems.get(id)?.read || marking.has(id)) { return; }
      marking.add(id);
      update((previous) => ({ ...previous, actionError: null, markingIds: Array.from(marking) }));
      try {
        await api.markNotificationRead(token, id);
        if (!active) { return; }
        revision += 1;
        locallyRead.add(id);
        const known = knownItems.get(id);
        const decrement = known?.read ? 0 : 1;
        if (known) { knownItems.set(id, { ...known, read: true }); }
        update((previous) => ({
          ...previous, items: previous.items.map((n) => n.id === id ? { ...n, read: true } : n),
          unreadCount: Math.max(0, previous.unreadCount - decrement),
          arrivals: previous.arrivals.filter((n) => n.id !== id),
        }));
        if (inFlight) { refreshAgain = true; }
        await refresh();
      } catch (err) {
        update((previous) => ({ ...previous,
          actionError: err instanceof Error ? err.message : 'Не удалось отметить уведомление' }));
      } finally {
        marking.delete(id);
        update((previous) => ({ ...previous, markingIds: Array.from(marking) }));
      }
    };

    const controls: Controller = {
      token, refresh, markRead,
      dismissArrival: (id) => update((previous) => ({
        ...previous, arrivals: previous.arrivals.filter((n) => n.id !== id),
      })),
    };
    controller.current = controls;
    const onVisibilityChange = () => {
      clearInterval(timer);
      if (visible()) {
        if (inFlight) { refreshAgain = true; }
        void refresh();
        timer = setInterval(() => { void refresh(); }, 5000);
      }
    };
    onVisibilityChange();
    document.addEventListener('visibilitychange', onVisibilityChange);
    return () => {
      active = false;
      clearInterval(timer);
      document.removeEventListener('visibilitychange', onVisibilityChange);
      if (controller.current === controls) { controller.current = null; }
    };
  }, [token]);

  const refresh = useCallback(() => controller.current?.token === token
    ? controller.current.refresh() : Promise.resolve(), [token]);
  const markRead = useCallback((id: number) => controller.current?.token === token
    ? controller.current.markRead(id) : Promise.resolve(), [token]);
  const dismissArrival = useCallback((id: number) => {
    if (controller.current?.token === token) { controller.current.dismissArrival(id); }
  }, [token]);
  const current = snapshot.token === token ? snapshot : emptySnapshot(token);
  return { items: current.items, unreadCount: current.unreadCount, arrivals: current.arrivals,
    loading: current.loading, error: current.actionError ?? current.loadError, markingIds: current.markingIds,
    refresh, markRead, dismissArrival };
}
