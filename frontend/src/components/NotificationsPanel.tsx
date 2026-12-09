import React, { useEffect, useRef } from 'react';
import { NotificationsState } from '../hooks/useNotifications';
import { NotificationContent } from './NotificationContent';
import { formatNotificationTime } from '../utils/formatNotificationTime';
import { EmptyState } from './ui/EmptyState';
import { LoadingBlock } from './ui/LoadingBlock';

interface NotificationsPanelProps {
  notifications: NotificationsState;
  open: boolean;
  onClose: () => void;
  onNavigateToIncident?: (incidentId: number) => void;
  onNavigateToMonitoringAlerts?: () => void;
}

export function NotificationsPanel({
  notifications,
  open,
  onClose,
  onNavigateToIncident,
  onNavigateToMonitoringAlerts,
}: NotificationsPanelProps) {
  const panelRef = useRef<HTMLDivElement>(null);
  const { items, loading, error, markingIds, refresh, markRead, dismissArrival } = notifications;

  useEffect(() => {
    if (open) { void refresh(); }
  }, [open, refresh]);

  useEffect(() => {
    if (!open) {
      return;
    }

    const handleClickOutside = (event: MouseEvent) => {
      if (panelRef.current && !panelRef.current.contains(event.target as Node)) {
        onClose();
      }
    };

    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, [open, onClose]);

  if (!open) {
    return null;
  }

  return (
    <div className="notifications__panel" ref={panelRef} role="region" aria-label="Уведомления">
      <div className="notifications__header">
        <h3>Уведомления</h3>
        <button type="button" className="btn btn--ghost" onClick={onClose} aria-label="Закрыть">
          ×
        </button>
      </div>
      {loading && <LoadingBlock label="Загрузка уведомлений…" inline />}
      {error && (
        <p className="text-error" role="alert" aria-live="polite">
          {error}
        </p>
      )}
      {!loading && !error && items.length === 0 && (
        <EmptyState title="Нет уведомлений" hint="Здесь появятся оповещения по инцидентам." />
      )}
      <ul className="notifications__list">
        {items.map((item) => {
          return (
            <li
              key={item.id}
              className={item.read ? 'notifications__item--read' : 'notifications__item--unread'}
              onClick={() => { if (!item.read) { void markRead(item.id); } }}
              onKeyDown={(event) => {
                if (event.target === event.currentTarget && !item.read
                  && (event.key === 'Enter' || event.key === ' ')) {
                  event.preventDefault();
                  void markRead(item.id);
                }
              }}
              role={item.read ? undefined : 'button'}
              tabIndex={item.read ? undefined : 0}
              aria-disabled={markingIds.includes(item.id) || undefined}
            >
              <time className="notifications__time" dateTime={item.createdAt}>
                {formatNotificationTime(item.createdAt)}
              </time>
              <NotificationContent item={item} onOpenIncident={onNavigateToIncident ? (incidentId) => {
                if (!item.read) { void markRead(item.id); }
                dismissArrival(item.id);
                onNavigateToIncident(incidentId);
              } : undefined} onOpenMonitoringAlerts={onNavigateToMonitoringAlerts ? () => {
                if (!item.read) { void markRead(item.id); }
                dismissArrival(item.id);
                onNavigateToMonitoringAlerts();
              } : undefined} />
            </li>
          );
        })}
      </ul>
    </div>
  );
}
