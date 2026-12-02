import { API_PREFIX } from './http';

export interface IntegrationResponse {
  status: number;
  ok: boolean;
  body: string;
}

/** Use external-system authentication and preserve error bodies for the Debug console. */
export async function ingestMonitoringEvent(apiKey: string, body: string): Promise<IntegrationResponse> {
  const response = await fetch(`${API_PREFIX}/integration/monitoring/events`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-Integration-Api-Key': apiKey,
    },
    body,
  });
  return { status: response.status, ok: response.ok, body: await response.text() };
}
