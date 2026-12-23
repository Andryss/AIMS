import { extractIncidentIds, extractRelatedEntities, parseIncidentId } from './relatedEntities';

describe('relatedEntities', () => {
  it('extracts distinct supported entities and normalizes duplicate references', () => {
    expect(extractRelatedEntities([' INCIDENT:7 ', 'EQUIPMENT:7', 'EQUIPMENT_MOVEMENT:7',
      'TENDER:7', 'DETENTION_REQUEST:7', 'MONITORING_ALERT:7', 'EQUIPMENT:007', 'INCIDENT:7']))
      .toEqual([
        { type: 'INCIDENT', id: 7 }, { type: 'EQUIPMENT', id: 7 },
        { type: 'EQUIPMENT_MOVEMENT', id: 7 }, { type: 'TENDER', id: 7 },
        { type: 'DETENTION_REQUEST', id: 7 }, { type: 'MONITORING_ALERT', id: 7 },
      ]);
  });

  it('ignores unknown entity types and malformed or unsafe identifiers', () => {
    expect(extractRelatedEntities(['OTHER:7', '', 'TENDER:0', 'TENDER:-1', 'TENDER:1.5',
      'TENDER:abc', 'TENDER:9007199254740992', 'TENDER:7:8', 'TENDER: 7']))
      .toEqual([]);
  });

  describe('parseIncidentId', () => {
    it('parses INCIDENT ref', () => {
      expect(parseIncidentId('INCIDENT:42')).toBe(42);
      expect(parseIncidentId('  INCIDENT:7  ')).toBe(7);
    });

    it('returns null for invalid ref', () => {
      expect(parseIncidentId('TASK:1')).toBeNull();
      expect(parseIncidentId('')).toBeNull();
    });
  });

  describe('extractIncidentIds', () => {
    it('extracts unique incident ids', () => {
      expect(
        extractIncidentIds(['INCIDENT:1', 'INCIDENT:2', 'INCIDENT:1', 'OTHER']),
      ).toEqual([1, 2]);
    });
  });
});
