# Live Notifications Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Automatically announce newly received notifications within the AIMS tab using a five-second polling interval.

**Architecture:** A shared `useNotifications(token)` hook owns the list, unread count, unseen arrivals and read actions. App passes this state to the header/panel and an independent toast component; existing notification endpoints supply all data.

**Tech Stack:** React 19, TypeScript, existing CSS, Jest and React Testing Library; no added dependencies.

**Spec:** `docs/superpowers/specs/2026-12-07-live-notifications-design.md`

## Global Constraints

- Poll every **5000 ms** in a visible authenticated tab, with no overlapping refreshes.
- Notify only inside the current tab; preserve role access to incident links.
- Suppress historical arrivals on initial load; detect new IDs independently of unread-count changes.
- Toast duration **20000 ms**, at most **3** visible in a stack beneath the header; pause expiry and its progress bar on hover/focus. List and toast share message/action content, omitting receipt time in the toast.
- Dismissal/expiry does not mark read; opening an incident does.
- Reuse existing APIs and dependencies; backend remains unchanged.

## Review Focus

- New arrivals while old ones are read must still appear even when unread count is unchanged.
- More than 20 new items between refreshes must not disappear behind pagination.
- A delayed response must not overwrite newer read state or data belonging to another user.
- Hidden-tab transitions and slow requests must not create concurrent pollers.
- Toast dismissal, expiry and queue promotion must not silently mark items read or steal focus.

## Task 1: Shared notification state and polling

**Files:** Create `frontend/src/hooks/useNotifications.ts` and `frontend/src/hooks/useNotifications.test.ts`; modify `frontend/src/hooks/useAuthSession.ts` and `frontend/src/hooks/useAuthSession.test.ts`.

**Interfaces:** Export `useNotifications(token: string | null): NotificationsState`. State exposes `items: NotificationItem[]`, `unreadCount: number`, `arrivals: NotificationItem[]`, `loading: boolean`, `error: string | null`, `refresh(): Promise<void>`, `markRead(id: number): Promise<void>` and `dismissArrival(id: number): void`. Existing auth hook retains authentication responsibilities and stops owning notification state.

- [x] Write hook tests asserting silent initial load, new arrivals only after advancing 5000 ms, no repeated IDs, and new arrivals when unread count is unchanged. Add cases for pagination across 20 items, delayed refresh/read ordering, session changes, hidden-tab resume, transient failure recovery and one request in flight.
- [x] Run `CI=true npm test -- --watchAll=false --runInBand src/hooks/useNotifications.test.ts`; confirm failures express the missing behavior before implementation.
- [x] Implement the shared state using existing APIs, session/request generations, one poller and visibility cleanup; fetch subsequent pages until the known boundary. Update auth-hook tests to preserve independent profile loading and late-response safety.
- [x] Run `CI=true npm test -- --watchAll=false --runInBand src/hooks/useNotifications.test.ts src/hooks/useAuthSession.test.ts`; expect all tests to pass.

## Task 2: Integrate panel and in-tab toast presentation

**Files:** Modify `frontend/src/App.tsx`, `frontend/src/App.test.tsx`, `frontend/src/components/AppHeader.tsx`, `frontend/src/components/NotificationsPanel.tsx`, `frontend/src/components/NotificationsPanel.test.tsx` and `frontend/src/styles/overlays.css`; create `frontend/src/components/NotificationToasts.tsx` and `frontend/src/components/NotificationToasts.test.tsx`.

**Interfaces:** Header receives the shared notification state. Panel consumes state/actions instead of fetching independently. `NotificationToasts` receives arrivals, read/dismiss callbacks and optional incident-navigation callback; it owns display/expiry timers, not server state.

- [x] Write component and App tests covering a notification appearing without opening the bell, panel/count synchronization, explicit incident navigation and marking read, role-restricted links, silent baseline, closing/expiry without read, three-card queue, hover/focus pause and cleanup on logout. Run the new cases and confirm the missing UI causes failure.
- [x] Render accessible cards in the lower right using existing CSS tokens, live announcements and explicit close/navigation buttons. Lift server state into App through Task 1's hook, preserving existing route behavior and errors from explicit read actions.
- [x] Run `CI=true npm test -- --watchAll=false --runInBand src/components/NotificationToasts.test.tsx src/components/NotificationsPanel.test.tsx src/App.test.tsx`; expect all cases to pass.
- [x] Run the full frontend suite with `CI=true npm test -- --watchAll=false --runInBand`, then `npm run lint` and `npm run build`; inspect and report any failure by name.
- [x] Review the final diff against the spec and report the resulting behavior and verification. Keep unrelated user files untouched; do not deploy or commit the feature without a separate instruction.
