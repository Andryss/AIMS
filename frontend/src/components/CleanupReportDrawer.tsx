import React, { FormEvent, useId, useState } from 'react';
import * as api from '../api/client';
import { useMutation } from '../hooks/useMutation';
import { CleanupReportResponse } from '../types';
import { FileUploadField } from './FileUploadField';
import { AttachmentDownloadList } from './AttachmentDownloadList';
import { PickerDrawerShell } from './PickerDrawerShell';
import { Button } from './ui/Button';
import { FormField } from './ui/FormField';
import { LoadingBlock } from './ui/LoadingBlock';

interface CleanupReportDrawerProps {
  token: string;
  incidentId: number;
  open: boolean;
  mode: 'create' | 'view';
  report: CleanupReportResponse | null;
  onClose: () => void;
  onCreated: (report: CleanupReportResponse) => void;
  onDownloadFile: (fileId: number, fileName?: string) => void;
  downloadingId: number | null;
}

export function CleanupReportDrawer({
  token,
  incidentId,
  open,
  mode,
  report,
  onClose,
  onCreated,
  onDownloadFile,
  downloadingId,
}: CleanupReportDrawerProps) {
  const titleId = useId();
  const [description, setDescription] = useState('');
  const [attachmentFiles, setAttachmentFiles] = useState<File[]>([]);
  const mutation = useMutation(JSON.stringify([token, incidentId, open, mode]));
  const { busy: submitting } = mutation;
  const trimmed = description.trim();
  const validationError = !trimmed ? 'Укажите описание выполнения'
    : !attachmentFiles.length ? 'Прикрепите хотя бы один файл' : null;
  const error = mutation.showValidation ? validationError : mutation.error;

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (mode !== 'create' || submitting) {
      return;
    }
    if (validationError) { mutation.rejectValidation(); return; }

    const request = mutation.start();
    if (!request) { return; }
    try {
      const uploaded = await api.uploadFiles(token, attachmentFiles);
      if (!request.isCurrent()) { return; }
      const fileIds = uploaded.map((f) => f.id);
      const created = await api.createCleanupReport(token, incidentId, trimmed, fileIds);
      if (!request.isCurrent()) { return; }
      setDescription('');
      setAttachmentFiles([]);
      onCreated(created);
      onClose();
    } catch (err: unknown) {
      request.fail(err, 'Не удалось сохранить отчёт');
    } finally {
      request.finish();
    }
  };

  const isCreate = mode === 'create';
  const busy = submitting;

  return (
    <PickerDrawerShell
      title={`Отчёт об очистке · инцидент №${incidentId}`}
      titleId={titleId}
      open={open}
      selecting={busy}
      onClose={onClose}
    >
      {isCreate ? (
        <>
          {error && (
            <div className="alert alert--error" role="alert" aria-live="polite">
              {error}
            </div>
          )}
          <form onSubmit={(event) => void handleSubmit(event)} className="form drawer-form">
            <FormField label="Описание выполнения" required>
              <textarea
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                rows={4}
                disabled={busy}
                required
              />
            </FormField>
            <FileUploadField
              label="Материалы"
              files={attachmentFiles}
              onChange={setAttachmentFiles}
              disabled={busy}
            />
            <div className="modal-actions">
              <Button type="button" variant="secondary" onClick={onClose} disabled={busy}>
                Отмена
              </Button>
              <Button type="submit" variant="primary" loading={busy}>
                Сохранить
              </Button>
            </div>
          </form>
        </>
      ) : report ? (
        <div className="cleanup-report-view">
          <section className="section">
            <h3 className="section__title">Описание выполнения</h3>
            <p className="cleanup-report-view__description">{report.description}</p>
          </section>
          <section className="section">
            <h3 className="section__title">Материалы</h3>
            {report.attachmentFileIds.length > 0 ? (
              <AttachmentDownloadList token={token}
                fileIds={report.attachmentFileIds}
                downloadingId={downloadingId}
                onDownload={onDownloadFile}
              />
            ) : (
              <p className="text-muted">Вложений нет</p>
            )}
          </section>
          <div className="modal-actions cleanup-report-view__actions">
            <button type="button" className="btn btn--secondary" onClick={onClose}>
              Закрыть
            </button>
          </div>
        </div>
      ) : (
        <LoadingBlock label="Загрузка отчёта…" inline />
      )}
    </PickerDrawerShell>
  );
}
