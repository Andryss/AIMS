import React, { useEffect, useState } from 'react';
import * as api from '../api/client';
import { EQUIPMENT_PAGE_SIZE } from '../equipmentLabels';
import { EquipmentListResponse, EquipmentResponse, EquipmentType } from '../types';
import { Button } from './ui/Button';
import { LoadingBlock } from './ui/LoadingBlock';
import { Pagination } from './ui/Pagination';

type PickerProps = {
  token: string;
  selected: Map<number, EquipmentResponse>;
  setSelected: React.Dispatch<React.SetStateAction<Map<number, EquipmentResponse>>>;
  submitting: boolean;
  error?: string | null;
} & (
  | { available: EquipmentResponse[]; type?: never; quantity?: never }
  | { available?: never; type: EquipmentType; quantity: number }
);

export function EquipmentPicker({ token, selected, setSelected, submitting, error, available, type, quantity }: PickerProps) {
  const [input, setInput] = useState('');
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState<EquipmentListResponse | null>(null);
  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [revision, setRevision] = useState(0);
  const returning = available != null;
  const searching = input.trim() === q;

  useEffect(() => {
    const timer = window.setTimeout(() => { setQ(input.trim()); setPage(0); }, 300);
    return () => window.clearTimeout(timer);
  }, [input]);

  useEffect(() => {
    if (!type) { return; }
    setResult(null);
    setLoadError(null);
    setLoading(false);
    if (!searching) { return; }
    let cancelled = false;
    setLoading(true);

    api.listEquipment(token, { q: q || undefined, type, status: 'AVAILABLE', page, size: EQUIPMENT_PAGE_SIZE })
      .then((response) => { if (!cancelled) { setResult(response); } })
      .catch((err: unknown) => {
        if (!cancelled) { setLoadError(err instanceof Error ? err.message : 'Не удалось загрузить оборудование'); }
      }).finally(() => { if (!cancelled) { setLoading(false); } });

    return () => { cancelled = true; };
  }, [token, type, searching, q, page, revision]);

  const matches = available ? available.filter((item) =>
    `${item.model} ${item.serialNumber}`.toLowerCase().includes(q.toLowerCase())) : result?.items ?? [];
  const candidates = (returning ? matches.slice(page * EQUIPMENT_PAGE_SIZE, (page + 1) * EQUIPMENT_PAGE_SIZE) : matches)
    .filter((item) => !selected.has(item.id));
  const add = (item: EquipmentResponse) => setSelected((previous) => new Map(previous).set(item.id, item));
  const remove = (id: number) => setSelected((previous) => {
    const next = new Map(previous);
    next.delete(id);
    return next;
  });

  return <>
    <div className="field">
      <input className="field__control" type="search" aria-label="Поиск оборудования"
        placeholder="Найти по модели или серийному номеру" value={input} disabled={submitting}
        onChange={(event) => { setInput(event.target.value); setPage(0); }} />
    </div>
    {loadError && <div className="alert alert--error" role="alert">{loadError}</div>}
    {loading && <LoadingBlock label="Загрузка доступного оборудования…" inline />}
    {searching && !loading && !loadError && candidates.length > 0 && (
      <ul className="equipment-search-results" aria-label="Найденное оборудование">
        {candidates.map((item) => <li key={item.id}>
          <Button variant="ghost" aria-label={`Добавить ${item.serialNumber}`} disabled={submitting || selected.size === quantity}
            onClick={() => add(item)}>{item.model} · {item.serialNumber}</Button>
        </li>)}
      </ul>
    )}
    {searching && !loading && !loadError && candidates.length === 0 && <p className="field__help">
      {matches.length > 0 ? 'Найденное оборудование уже выбрано' : 'Доступное оборудование не найдено'}
    </p>}
    {searching && !loadError && (returning ? matches.length > EQUIPMENT_PAGE_SIZE : result && result.totalPages > 1) && (
      <Pagination page={page} totalPages={returning ? Math.ceil(matches.length / EQUIPMENT_PAGE_SIZE) : result!.totalPages}
        totalElements={returning ? matches.length : result!.totalElements} loading={loading || submitting} onChange={setPage} />
    )}
    <section aria-label="Выбранное оборудование" className="equipment-selection">
      <h3>Выбрано: {selected.size}{quantity && ` из ${quantity}`}</h3>
      {selected.size === 0 && <p className="field__help">Добавьте оборудование из результатов поиска</p>}
      {Array.from(selected.values()).map((item) => <div key={item.id} className="equipment-selection__item">
        <span>{item.model} · {item.serialNumber}</span>
        <Button variant="ghost" size="sm" disabled={submitting} aria-label={`Убрать ${item.serialNumber}`}
          onClick={() => remove(item.id)}>×</Button>
      </div>)}
    </section>
    {((!returning && error) || loadError) && <Button variant="outline" onClick={() => setRevision((value) => value + 1)} disabled={loading || submitting}>
      Обновить доступность
    </Button>}
  </>;
}
