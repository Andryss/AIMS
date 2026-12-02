import React, { useState } from 'react';
import { ingestMonitoringEvent, IntegrationResponse } from '../api/client';
import { useMutation } from '../hooks/useMutation';
import { Button } from './ui/Button';
import { Card, CardHeader } from './ui/Card';
import { FormField } from './ui/FormField';

function monitoringEventExample(): string {
  return JSON.stringify({
    externalEventId: `debug-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`,
    sourceSystem: 'EXTERNAL_MONITORING_V1',
    detectedAt: new Date().toISOString(),
    location: 'Санкт-Петербург, Невский проспект, 1',
    eventType: 'UNIDENTIFIED_SIGHTING',
    description: 'Камера наблюдения зафиксировала неопознанный летающий объект.',
    mediaUrls: [],
  }, null, 2);
}

function formatResponse(body: string): string {
  if (!body) { return ''; }
  try { return JSON.stringify(JSON.parse(body), null, 2); }
  catch { return body; }
}

export function DebugTab() {
  const [apiKey, setApiKey] = useState('');
  const [body, setBody] = useState(monitoringEventExample);
  const [response, setResponse] = useState<IntegrationResponse | null>(null);
  const mutation = useMutation('monitoring-event');

  const execute = async (event: React.FormEvent) => {
    event.preventDefault();
    if (mutation.isBusy()) { return; }
    setResponse(null);
    if (!apiKey.trim()) {
      mutation.setError('Введите ключ доступа.');
      return;
    }
    try {
      const parsed = JSON.parse(body);
      if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) { throw new Error(); }
    } catch {
      mutation.setError('Тело запроса должно быть корректным JSON-объектом.');
      return;
    }
    const request = mutation.start();
    if (!request) { return; }
    try {
      const result = await ingestMonitoringEvent(apiKey, body);
      if (request.isCurrent()) { setResponse(result); }
    } catch {
      request.fail(null, 'Не удалось выполнить запрос. Проверьте соединение и доступность сервера.');
    } finally {
      request.finish();
    }
  };

  const fillExample = () => {
    setBody(monitoringEventExample());
    setResponse(null);
    mutation.setError(null);
  };

  return (
    <Card>
      <CardHeader title="Debug" />
      <form className="form" onSubmit={execute} noValidate aria-busy={mutation.busy}>
        <FormField label="Операция">
          <select defaultValue="monitoring-event" disabled={mutation.busy}>
            <option value="monitoring-event">Создать внешнее событие мониторинга</option>
          </select>
        </FormField>
        <div className="field">
          <span className="field__label">Путь</span>
          <code className="debug__endpoint">POST /api/v1/integration/monitoring/events</code>
        </div>
        <FormField label="Ключ доступа" required>
          <input type="password" value={apiKey} autoComplete="off" required disabled={mutation.busy}
            onChange={(event) => { setApiKey(event.target.value); mutation.setError(null); }} />
        </FormField>
        <FormField label="Тело запроса" required>
          <textarea className="debug__json" value={body} rows={16} spellCheck={false} required disabled={mutation.busy}
            onChange={(event) => { setBody(event.target.value); mutation.setError(null); }} />
        </FormField>
        {mutation.error && <div className="alert alert--error" role="alert">{mutation.error}</div>}
        <div className="debug__actions">
          <Button type="submit" loading={mutation.busy}>Выполнить</Button>
          <Button variant="outline" onClick={fillExample} disabled={mutation.busy}>Заполнить пример</Button>
        </div>
      </form>
      {response && (
        <section className="section" aria-label="Ответ сервера">
          <h3 className="section__title">Код ответа</h3>
          <p role={response.ok ? 'status' : 'alert'}><code>HTTP {response.status}</code></p>
          <h3 className="section__title">Тело ответа</h3>
          <pre className="debug__response" aria-label="Тело ответа">{formatResponse(response.body)}</pre>
        </section>
      )}
    </Card>
  );
}
