import React from 'react';
import { NotificationItem } from '../types';
import { extractRelatedEntities, RelatedEntityType } from '../utils/relatedEntities';

export type NotificationNavigation = Partial<Record<RelatedEntityType, (id: number) => void>>;

const ENTITY_LABELS: Record<RelatedEntityType, string> = {
  INCIDENT: 'Инцидент', EQUIPMENT: 'Оборудование', EQUIPMENT_MOVEMENT: 'Заявка на оборудование',
  TENDER: 'Тендер', DETENTION_REQUEST: 'Заявка на заключение', MONITORING_ALERT: 'Входящие алерты',
};

/** Shared message and entity actions for the notification list and toast. */
export function NotificationContent({ item, entityNavigation = {}, onOpen }: {
  item: NotificationItem;
  entityNavigation?: NotificationNavigation;
  onOpen?: () => void;
}) {
  const actions: Array<{ key: string; label: string; open: () => void }> = [];
  const seen = new Set<string>();
  for (const entity of extractRelatedEntities(item.relatedEntities)) {
    const navigate = entityNavigation[entity.type];
    const monitoring = entity.type === 'MONITORING_ALERT';
    const key = monitoring ? entity.type : `${entity.type}:${entity.id}`;
    if (!navigate || seen.has(key)) {
      continue;
    }
    seen.add(key);
    actions.push({ key, label: ENTITY_LABELS[entity.type] + (monitoring ? '' : ` №${entity.id}`),
      open: () => navigate(entity.id) });
  }
  return <>
    <p className="notifications__message">{item.message}</p>
    {actions.length > 0 && <div className="notifications__actions">
      {actions.map((action) => <button key={action.key} type="button" className="btn btn--outline btn--sm"
        onClick={(event) => {
          event.stopPropagation();
          onOpen?.();
          action.open();
        }}>{action.label}</button>)}
    </div>}
  </>;
}
