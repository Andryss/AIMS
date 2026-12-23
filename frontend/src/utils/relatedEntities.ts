import { positiveId } from './params';

const ENTITY_TYPES = ['INCIDENT', 'EQUIPMENT', 'EQUIPMENT_MOVEMENT', 'TENDER',
  'DETENTION_REQUEST', 'MONITORING_ALERT'] as const;
export type RelatedEntityType = typeof ENTITY_TYPES[number];
export interface RelatedEntity { type: RelatedEntityType; id: number; }
const SUPPORTED_TYPES: ReadonlySet<string> = new Set(ENTITY_TYPES);

export function extractRelatedEntities(refs: string[]): RelatedEntity[] {
  const entities: RelatedEntity[] = [];
  const seen = new Set<string>();
  for (const ref of refs) {
    const match = /^([A-Z_]+):(\d+)$/.exec(ref.trim());
    if (!match || !SUPPORTED_TYPES.has(match[1])) {
      continue;
    }
    const id = positiveId(match[2]);
    if (id === undefined) {
      continue;
    }
    const type = match[1] as RelatedEntityType;
    const key = `${type}:${id}`;
    if (!seen.has(key)) {
      seen.add(key);
      entities.push({ type, id });
    }
  }
  return entities;
}

export function parseIncidentId(ref: string): number | null {
  const entity = extractRelatedEntities([ref])[0];
  return entity?.type === 'INCIDENT' ? entity.id : null;
}

export function extractIncidentIds(relatedEntities: string[]): number[] {
  return extractRelatedEntities(relatedEntities).filter((entity) => entity.type === 'INCIDENT')
    .map((entity) => entity.id);
}
