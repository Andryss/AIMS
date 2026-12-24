import React, { useEffect, useState } from 'react';
import { Button } from './Button';
import { FormField } from './FormField';
import { Modal } from './Modal';

interface ConfirmReasonDialogProps {
  open: boolean;
  title: string;
  onClose: () => void;
  busy: boolean;
  reason: string;
  onReasonChange: (reason: string) => void;
  onConfirm: () => void;
  error?: string | null;
  label?: string;
  maxLength?: number | null;
  disableEmpty?: boolean;
}

export function ConfirmReasonDialog({ open, title, onClose, busy, reason, onReasonChange, onConfirm,
  error, label = 'Причина', maxLength = 4000, disableEmpty = false }: ConfirmReasonDialogProps) {
  const [submitted, setSubmitted] = useState(false);
  useEffect(() => { setSubmitted(false); }, [open]);
  const missingReason = !reason.trim();
  const message = submitted && missingReason ? 'Укажите причину' : error;

  return <Modal open={open} title={title} onClose={onClose} busy={busy} className="modal--narrow">
    {message && <div className="alert alert--error" role="alert" aria-live="polite">{message}</div>}
    <form className="form" onSubmit={(event) => {
      event.preventDefault();
      if (busy) { return; }
      setSubmitted(true);
      if (!missingReason) { onConfirm(); }
    }}>
      <FormField label={label} required><textarea required rows={4} maxLength={maxLength ?? undefined} value={reason}
        disabled={busy} onChange={(event) => onReasonChange(event.target.value)} /></FormField>
      <div className="modal-actions"><Button variant="secondary" disabled={busy} onClick={onClose}>Отмена</Button>
        <Button type="submit" loading={busy} disabled={disableEmpty && missingReason}>Подтвердить</Button></div>
    </form>
  </Modal>;
}
