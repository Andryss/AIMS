import React from 'react';
import { NotificationItem } from '../types';
import { extractIncidentIds } from '../utils/relatedEntities';

/** Shared message and entity actions for the notification list and toast. */
export function NotificationContent({ item, onOpenIncident, onOpenMonitoringAlerts }: {
  item: NotificationItem;
  onOpenIncident?: (id: number) => void;
  onOpenMonitoringAlerts?: () => void;
}) {
  const incidentIds = extractIncidentIds(item.relatedEntities);
  const hasMonitoringAlert = item.relatedEntities.some((ref) => /^MONITORING_ALERT:[1-9]\d*$/.test(ref.trim()));
  return <>
    <p className="notifications__message">{item.message}</p>
    {((incidentIds.length > 0 && onOpenIncident) || (hasMonitoringAlert && onOpenMonitoringAlerts))
      && <div className="notifications__actions">
      {onOpenIncident && incidentIds.map((id) => <button key={id} type="button" className="btn btn--outline btn--sm"
        onClick={(event) => { event.stopPropagation(); onOpenIncident(id); }}>Инцидент №{id}</button>)}
      {hasMonitoringAlert && onOpenMonitoringAlerts && <button type="button" className="btn btn--outline btn--sm"
        onClick={(event) => { event.stopPropagation(); onOpenMonitoringAlerts(); }}>Входящие алерты</button>}
    </div>}
  </>;
}
