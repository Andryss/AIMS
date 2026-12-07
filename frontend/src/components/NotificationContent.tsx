import React from 'react';
import { NotificationItem } from '../types';
import { extractIncidentIds } from '../utils/relatedEntities';

/** Shared message and entity actions for the notification list and toast. */
export function NotificationContent({ item, onOpenIncident }: {
  item: NotificationItem;
  onOpenIncident?: (id: number) => void;
}) {
  const incidentIds = extractIncidentIds(item.relatedEntities);
  return <>
    <p className="notifications__message">{item.message}</p>
    {incidentIds.length > 0 && onOpenIncident && <div className="notifications__actions">
      {incidentIds.map((id) => <button key={id} type="button" className="btn btn--outline btn--sm"
        onClick={(event) => { event.stopPropagation(); onOpenIncident(id); }}>Инцидент №{id}</button>)}
    </div>}
  </>;
}
