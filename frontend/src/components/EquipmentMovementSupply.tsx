import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import * as api from '../api/client';
import { EQUIPMENT_PAGE_SIZE, EQUIPMENT_TYPE_LABELS } from '../equipmentLabels';
import { usePaginatedResource } from '../hooks/usePaginatedResource';
import { TENDER_STATUS_LABELS } from '../tenderLabels';
import { EquipmentType } from '../types';
import { TenderEditorModal } from './TenderEditorModal';
import { Button } from './ui/Button';
import { Pagination } from './ui/Pagination';

interface MovementProps {
  token: string;
  movementId: number;
}

interface StockProps extends MovementProps {
  type: EquipmentType;
  quantity: number;
  incidentId: number;
  canPurchase: boolean;
  onSaved: () => void;
}

export function MovementStock({ token, movementId, type, quantity, incidentId, canPurchase, onSaved }: StockProps) {
  const [creating, setCreating] = useState(false);
  const { result, loading, error, reload } = usePaginatedResource({
    scopeKey: JSON.stringify([token, movementId, type]), page: 0,
    load: () => api.listEquipment(token, { type, status: 'AVAILABLE', page: 0, size: 1 }),
    errorMessage: 'Не удалось загрузить остатки', onPageCorrection: () => {},
  });
  if (error) {
    return <div role="alert" className="alert alert--error">{error} <Button onClick={reload}>Повторить</Button></div>;
  }
  if (loading || !result || result.totalElements >= quantity) { return null; }
  const shortage = quantity - result.totalElements;
  return <section className="section" aria-label="Нехватка оборудования">
    <dl className="data-list">
      <div className="data-list__row"><dt>Не хватает</dt><dd>{shortage}</dd></div>
    </dl>
    {canPurchase && <div className="card__actions">
      <Button onClick={() => setCreating(true)}>Создать тендер</Button>
    </div>}
    {creating && canPurchase && <TenderEditorModal token={token} open tender={null} incidentId={incidentId}
      demand={{ id: movementId, type, shortage }} onClose={() => setCreating(false)} onSaved={onSaved} />}
  </section>;
}

export function MovementTenders({ token, movementId }: MovementProps) {
  const [page, setPage] = useState(0);
  const { result, loading, error, reload } = usePaginatedResource({
    scopeKey: JSON.stringify([token, movementId]), page,
    load: (next) => api.listTenders(token, { equipmentMovementId: movementId, page: next, size: EQUIPMENT_PAGE_SIZE }),
    errorMessage: 'Не удалось загрузить связанные тендеры', onPageCorrection: setPage,
  });
  if (error) {
    return <div role="alert" className="alert alert--error">{error} <Button onClick={reload}>Повторить</Button></div>;
  }
  if (!result?.items.length) { return null; }
  return <section className="section">
    <h3>Тендеры по заявке</h3>
    <ul>{result.items.map((tender) => <li key={tender.id}>
      <Link to={`/tenders/${tender.id}`}>Тендер #{tender.id}</Link>
      {' · '}{EQUIPMENT_TYPE_LABELS[tender.equipmentType]} · {tender.quantity} шт. · {TENDER_STATUS_LABELS[tender.status]}
    </li>)}</ul>
    {result.totalPages > 1 && <Pagination page={page} totalPages={result.totalPages}
      totalElements={result.totalElements} onChange={setPage} loading={loading} />}
  </section>;
}
