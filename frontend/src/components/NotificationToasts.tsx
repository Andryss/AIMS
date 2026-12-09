import React, { useEffect, useRef, useState } from 'react';
import { NotificationItem } from '../types';
import { NotificationContent } from './NotificationContent';

const DISPLAY_DURATION_MS = 20000;

interface Props {
  items: NotificationItem[];
  onRead(id: number): Promise<void>;
  onDismiss(id: number): void;
  onNavigateToIncident?: (id: number) => void;
  onNavigateToMonitoringAlerts?: () => void;
}

function NotificationCard({ item, hidden, onRead, onDismiss, onNavigateToIncident, onNavigateToMonitoringAlerts }:
  Omit<Props, 'items'> & { item: NotificationItem; hidden: boolean }) {
  const remaining = useRef(DISPLAY_DURATION_MS);
  const [timeLeft, setTimeLeft] = useState(DISPLAY_DURATION_MS);
  const [hovered, setHovered] = useState(false);
  const [focused, setFocused] = useState(false);
  const paused = hidden || hovered || focused;
  useEffect(() => {
    if (paused) { return; }
    const started = Date.now();
    const timeAtStart = remaining.current;
    setTimeLeft(timeAtStart);
    const progress = setInterval(() => {
      setTimeLeft(Math.max(0, timeAtStart - (Date.now() - started)));
    }, 100);
    const timer = setTimeout(() => onDismiss(item.id), timeAtStart);
    return () => {
      clearTimeout(timer);
      clearInterval(progress);
      remaining.current = Math.max(0, timeAtStart - (Date.now() - started));
    };
  }, [item.id, onDismiss, paused]);

  return <article className="notification-toast notifications__item--unread" aria-label={`Уведомление ${item.id}`}
    onMouseEnter={() => setHovered(true)} onMouseLeave={() => setHovered(false)}
    onFocus={() => setFocused(true)} onBlur={(event) => {
      if (!event.currentTarget.contains(event.relatedTarget as Node | null)) { setFocused(false); }
    }}>
    <button type="button" className="btn btn--ghost notification-toast__close" aria-label="Закрыть уведомление"
      onClick={() => onDismiss(item.id)}>×</button>
    <NotificationContent item={item} onOpenIncident={onNavigateToIncident ? (id) => {
      void onRead(item.id);
      onDismiss(item.id);
      onNavigateToIncident(id);
    } : undefined} onOpenMonitoringAlerts={onNavigateToMonitoringAlerts ? () => {
      void onRead(item.id);
      onDismiss(item.id);
      onNavigateToMonitoringAlerts();
    } : undefined} />
    <div className="notification-toast__lifetime" role="progressbar" aria-label="До скрытия уведомления"
      aria-valuemin={0} aria-valuemax={20} aria-valuenow={Math.ceil(timeLeft / 1000)}
      aria-valuetext={`${Math.ceil(timeLeft / 1000)} с`} aria-live="off">
      <div className="notification-toast__remaining" style={{ transform: `scaleX(${timeLeft / DISPLAY_DURATION_MS})` }} />
    </div>
  </article>;
}

export function NotificationToasts({ items, ...actions }: Props) {
  const [hidden, setHidden] = useState(() => document.visibilityState === 'hidden');
  useEffect(() => {
    const onVisibilityChange = () => setHidden(document.visibilityState === 'hidden');
    document.addEventListener('visibilitychange', onVisibilityChange);
    return () => document.removeEventListener('visibilitychange', onVisibilityChange);
  }, []);
  return <div className="notification-toasts" role="region" aria-label="Новые уведомления"
    aria-live="polite" aria-relevant="additions" hidden={hidden}>
    {items.slice(0, 3).map((item) => <NotificationCard key={item.id} item={item} hidden={hidden} {...actions} />)}
  </div>;
}
