import React, { FormEvent, useEffect, useState } from 'react';
import * as api from '../api/client';
import { EQUIPMENT_TYPE_LABELS, outstandingEquipment } from '../equipmentLabels';
import { useMutation } from '../hooks/useMutation';
import { EquipmentType, EquipmentMovementResponse, EquipmentResponse, SaveEquipmentMovementRequest } from '../types';

import { Button } from './ui/Button';
import { FormField } from './ui/FormField';
import { Modal } from './ui/Modal';
import { LoadingBlock } from './ui/LoadingBlock';
import { EquipmentPicker } from './EquipmentPicker';

interface EquipmentMovementEditorModalProps {
  token: string;
  open: boolean;
  incidentId: number;
  movement?: EquipmentMovementResponse | null;
  sourceIssue?: EquipmentMovementResponse | null;
  onClose: () => void;
  onSaved: (movement: EquipmentMovementResponse) => void;
}

export function EquipmentMovementEditorModal({ token, open, incidentId, movement = null,
  sourceIssue = null, onClose, onSaved }: EquipmentMovementEditorModalProps) {
  const returning = movement?.operation === 'RETURN' || sourceIssue != null;
  const [source, setSource] = useState<EquipmentMovementResponse | null>(sourceIssue);
  const [selected, setSelected] = useState<Map<number, EquipmentResponse>>(new Map());
  const [comment, setComment] = useState('');
  const [type, setType] = useState<EquipmentType | ''>('');
  const [quantity, setQuantity] = useState('1');
  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const mutation = useMutation(JSON.stringify([token, open, incidentId, movement?.id, sourceIssue?.id]));
  const { busy: submitting, setError } = mutation;
  const [revision, setRevision] = useState(0);
  const sourceId = sourceIssue?.id ?? movement?.sourceIssueMovementId;

  useEffect(() => {
    if (!open) { return; }
    setSelected(new Map(movement?.equipment.map((item) => [item.id, item]) ?? []));
    setComment(movement?.comment ?? '');
    setSource(sourceIssue);
    setType(movement?.equipmentType ?? '');
    setQuantity(String(movement?.quantity ?? 1));
    setError(null); setLoadError(null); setLoading(false);
  }, [open, token, incidentId, movement, sourceIssue, setError]);

  useEffect(() => {
    if (!open || !returning || !sourceId) { return; }
    let cancelled = false;
    setLoading(true);
    setLoadError(null);

    api.getEquipmentMovement(token, sourceId)
      .then((response) => { if (!cancelled) { setSource(response); } })
      .catch((err: unknown) => {
        if (!cancelled) { setLoadError(err instanceof Error ? err.message : 'Не удалось загрузить оборудование'); }
      }).finally(() => { if (!cancelled) { setLoading(false); } });

    return () => { cancelled = true; };
  }, [token, open, returning, sourceId, revision]);

  if (!open) { return null; }

  const available = source ? outstandingEquipment(source.equipment, source.id) : [];
  const count = Number(quantity);
  const invalidIssue = !type || !Number.isInteger(count) || count < 1 || count > 2147483647;
  const equipmentIds = Array.from(selected.keys());
  const availableIds = new Set(available.map((item) => item.id));
  const missingSelection = !source || !equipmentIds.length;
  const unavailable = equipmentIds.some((id) => !availableIds.has(id));
  const returnError = missingSelection ? 'Выберите оборудование'
    : unavailable ? 'Выбранное оборудование больше не числится по этой выдаче. Обновите доступность' : null;
  const issueError = invalidIssue ? 'Укажите тип оборудования и целое положительное количество' : null;
  const error = mutation.showValidation ? (returning ? returnError : issueError) : mutation.error;

  const close = () => { if (!mutation.isBusy()) { onClose(); } };
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (mutation.isBusy()) { return; }
    let payload: SaveEquipmentMovementRequest;
    if (returning) {
      if (missingSelection || unavailable) { mutation.rejectValidation(); return; }
      payload = { operation: 'RETURN', incidentId: source.incidentId, sourceIssueMovementId: source.id,
        equipmentIds };
    } else {
      if (invalidIssue) { mutation.rejectValidation(); return; }
      payload = { operation: 'ISSUE', incidentId, equipmentType: type, quantity: count };
    }
    if (comment.trim()) { payload.comment = comment.trim(); }
    const session = mutation.start();
    if (!session) { return; }

    try {
      const saved = movement
        ? await api.updateEquipmentMovement(token, movement.id, payload)
        : await api.createEquipmentMovement(token, payload);
      if (!session.isCurrent()) { return; }
      onSaved(saved);
      onClose();
    } catch (err: unknown) {
      session.fail(err, 'Не удалось сохранить заявку');
    } finally {
      session.finish();
    }
  };

  return (
    <Modal open={open} title={movement ? 'Редактировать заявку' : returning ? 'Заявка на возврат' : 'Заявка на выдачу'} onClose={close} busy={submitting} className="modal--equipment">
      <p>Инцидент #{returning ? source?.incidentId ?? incidentId : incidentId}
        {returning && sourceId ? ` · По выдаче #${sourceId}` : ''}</p>
      {error && <div className="alert alert--error" role="alert">{error}</div>}
      <form className="form" onSubmit={submit} noValidate>
        {returning ? <>
          {loadError && <div className="alert alert--error" role="alert">{loadError}</div>}
          {loading && <LoadingBlock label="Загрузка оборудования…" inline />}
          <EquipmentPicker token={token} available={available} selected={selected}
            setSelected={setSelected} submitting={loading || submitting} />
          {(loadError || error) && <Button variant="outline" disabled={loading || submitting}
            onClick={() => setRevision((value) => value + 1)}>Обновить доступность</Button>}
        </> : <>
          <FormField label="Тип оборудования" required>
            <select required disabled={submitting} value={type}
              onChange={(event) => setType(event.target.value as EquipmentType | '')}>
              <option value="">Выберите тип</option>
              {Object.entries(EQUIPMENT_TYPE_LABELS).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
            </select>
          </FormField>
          <FormField label="Количество" required>
            <input type="number" min={1} max={2147483647} step={1} required disabled={submitting}
              value={quantity} onChange={(event) => setQuantity(event.target.value)} />
          </FormField>
        </>}
        <FormField label="Комментарий">
          <textarea value={comment} maxLength={4000} rows={3} disabled={submitting}
            onChange={(event) => setComment(event.target.value)} />
        </FormField>
        <div className="modal-actions">
          <Button variant="secondary" onClick={close} disabled={submitting}>Отмена</Button>
          <Button type="submit" loading={submitting} disabled={loading || Boolean(loadError)}>
            {movement ? 'Сохранить' : 'Создать заявку'}
          </Button>
        </div>
      </form>
    </Modal>
  );
}
