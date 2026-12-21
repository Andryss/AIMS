import React, { useEffect, useState } from 'react';
import * as api from '../api/client';
import { EQUIPMENT_TYPE_LABELS, MOVEMENT_STATUS_LABELS } from '../equipmentLabels';
import { equipmentMovementTransitions } from '../domain/equipmentMovementTransitions';
import { useMutation } from '../hooks/useMutation';
import { EquipmentMovementResponse, EquipmentMovementStatus, EquipmentResponse, UserSummary } from '../types';
import { EquipmentPicker } from './EquipmentPicker';
import { EmployeeSearch } from './EmployeeSearch';
import { Button } from './ui/Button';
import { ConfirmReasonDialog } from './ui/ConfirmReasonDialog';
import { Modal } from './ui/Modal';
import { StatusChip } from './ui/StatusChip';
import { StatusSelect } from './ui/StatusSelect';

interface EquipmentMovementStatusSelectProps {
  token: string;
  movement: EquipmentMovementResponse;
  canCreate: boolean;
  canProcess: boolean;
  currentUserId?: number;
  disabled?: boolean;
  onChanged: (movement: EquipmentMovementResponse) => void;
}

export function EquipmentMovementStatusSelect({ token, movement, canCreate, canProcess, currentUserId,
  disabled, onChanged }: EquipmentMovementStatusSelectProps) {
  const [target, setTarget] = useState<EquipmentMovementStatus | null>(null);
  const [comment, setComment] = useState('');
  const [recipient, setRecipient] = useState<UserSummary | null>(null);
  const [selected, setSelected] = useState<Map<number, EquipmentResponse>>(new Map());
  const ready = recipient != null && selected.size === movement.quantity;
  const scopeKey = JSON.stringify([token, movement.id, movement.status, movement.equipmentType, movement.quantity]);
  const mutation = useMutation(scopeKey);
  const { busy: saving, error, setError } = mutation;
  const options = equipmentMovementTransitions(movement, canCreate, canProcess, currentUserId, disabled);
  useEffect(() => { setTarget(null); setComment(''); setRecipient(null); }, [scopeKey]);
  const close = () => {
    if (!mutation.isBusy()) { setTarget(null); setRecipient(null); setError(null); }
  };

  const save = async (status: EquipmentMovementStatus, reason?: string) => {
    if (!options.includes(status)) { return; }
    const issuing = status === 'COMPLETED' && movement.operation === 'ISSUE';
    if (issuing && !ready) { return; }
    const session = mutation.start();
    if (!session) { return; }
    try {
      const updated = await api.changeEquipmentMovementStatus(token, movement.id,
        { status, ...(reason ? { comment: reason } : {}),
          ...(issuing ? { recipientUserId: recipient?.id, equipmentIds: Array.from(selected.keys()) } : {}) });
      if (!session.isCurrent()) { return; }
      onChanged(updated);
      setTarget(null);
    } catch (err: unknown) {
      session.fail(err, 'Не удалось изменить статус заявки');
    } finally {
      session.finish();
    }
  };

  return <div className="equipment-status">
    {options.length > 0 ? <StatusSelect label="Статус заявки" disabled={disabled} busy={saving}
      value={movement.status} options={options} labels={MOVEMENT_STATUS_LABELS} onChange={(next) => {
        setError(null);
        if (next === 'COMPLETED' && movement.operation === 'ISSUE') { setRecipient(null); setSelected(new Map()); setTarget(next); }
        else if (next === 'CANCELLED' || next === 'REJECTED') { setComment(''); setTarget(next); }
        else { void save(next); }
      }} /> : <StatusChip status={movement.status.toLowerCase()} label={MOVEMENT_STATUS_LABELS[movement.status]} />}
    {saving && <span className="status-select__loading" role="status">Сохранение…</span>}
    {error && !target && <div className="alert alert--error" role="alert">{error}</div>}
    <Modal open={target === 'COMPLETED'} className="modal--equipment" title="Выдача оборудования" busy={saving} onClose={close}>
      {error && <div className="alert alert--error" role="alert">{error}</div>}
      <form className="form" onSubmit={(event) => { event.preventDefault(); void save('COMPLETED'); }}>
        <strong>{EQUIPMENT_TYPE_LABELS[movement.equipmentType]} · {movement.quantity} шт.</strong>
        <EquipmentPicker token={token} type={movement.equipmentType} quantity={movement.quantity}
          selected={selected} setSelected={setSelected} submitting={saving} error={error} />
        <EmployeeSearch token={token} label="Получатель" required value={recipient} disabled={saving}
          onChange={setRecipient} />
        <div className="modal-actions">
          <Button variant="secondary" disabled={saving} onClick={close}>Отмена</Button>
          <Button type="submit" disabled={!ready} loading={saving}>Выдать</Button>
        </div>
      </form>
    </Modal>
    <ConfirmReasonDialog open={target === 'CANCELLED' || target === 'REJECTED'}
      title={target === 'CANCELLED' ? 'Отменить заявку' : 'Отклонить заявку'}
      busy={saving} error={error} reason={comment} onReasonChange={setComment} onClose={close}
      onConfirm={() => {
        if (!comment.trim()) { setError('Укажите причину'); return; }
        if (target) { void save(target, comment.trim()); }
      }} />
  </div>;
}
