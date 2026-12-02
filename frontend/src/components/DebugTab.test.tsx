import React from 'react';
import { act, fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { DebugTab } from './DebugTab';

const mockFetch = jest.fn();
const originalFetch = global.fetch;

function response(status: number, body: string): Response {
  return { status, ok: status >= 200 && status < 300, text: async () => body } as Response;
}

function fillRequest(body: string) {
  fireEvent.change(screen.getByLabelText(/^Ключ доступа/), { target: { value: 'test-integration-key' } });
  fireEvent.change(screen.getByLabelText(/^Тело запроса/), { target: { value: body } });
}

beforeEach(() => {
  mockFetch.mockReset();
  global.fetch = mockFetch;
});

afterAll(() => { global.fetch = originalFetch; });

it('provides a complete example and regenerates its id without losing the key', () => {
  render(<DebugTab />);
  expect(screen.getByRole('combobox', { name: 'Операция' })).toHaveValue('monitoring-event');
  const editor = screen.getByLabelText(/^Тело запроса/) as HTMLTextAreaElement;
  const example = JSON.parse(editor.value);
  expect(example).toEqual({
    externalEventId: expect.any(String),
    sourceSystem: 'EXTERNAL_MONITORING_V1',
    detectedAt: expect.any(String),
    location: 'Санкт-Петербург, Невский проспект, 1',
    eventType: 'UNIDENTIFIED_SIGHTING',
    description: 'Камера наблюдения зафиксировала неопознанный летающий объект.',
    mediaUrls: [],
  });
  expect(example.externalEventId).not.toBe('');
  expect(Math.abs(Date.now() - Date.parse(example.detectedAt))).toBeLessThan(5000);
  fillRequest('{}');
  userEvent.click(screen.getByRole('button', { name: 'Заполнить пример' }));
  expect(JSON.parse(editor.value).externalEventId).not.toBe(example.externalEventId);
  expect(screen.getByLabelText(/^Ключ доступа/)).toHaveValue('test-integration-key');
  expect(mockFetch).not.toHaveBeenCalled();
});

it('posts the edited JSON with the integration key and displays the actual response', async () => {
  mockFetch.mockResolvedValue(response(201, '{"id":42,"status":"NEW"}'));
  render(<DebugTab />);
  const body = '{"externalEventId":"acceptance-42","description":"Проверка"}';
  fillRequest(body);
  await userEvent.click(screen.getByRole('button', { name: 'Выполнить' }));
  expect(await screen.findByText('HTTP 201')).toBeInTheDocument();
  expect(screen.getByLabelText('Тело ответа')).toHaveTextContent('"id": 42');
  expect(screen.getByRole('status')).toHaveTextContent('HTTP 201');
  expect(mockFetch).toHaveBeenCalledTimes(1);
  const [url, options] = mockFetch.mock.calls[0];
  expect(url).toBe('/api/v1/integration/monitoring/events');
  expect(options.method).toBe('POST');
  expect(options.body).toBe(body);
  const headers = new Headers(options.headers);
  expect(headers.get('X-Integration-Api-Key')).toBe('test-integration-key');
  expect(headers.get('Content-Type')).toBe('application/json');
  expect(headers.has('Authorization')).toBe(false);
});

it.each(['{invalid json', 'null', '[]'])('rejects invalid request objects before sending: %s', async (body) => {
  render(<DebugTab />);
  fillRequest(body);
  await userEvent.click(screen.getByRole('button', { name: 'Выполнить' }));
  expect(screen.getByRole('alert')).toHaveTextContent('JSON');
  expect(mockFetch).not.toHaveBeenCalled();
});

it('requires a nonblank key before sending', async () => {
  render(<DebugTab />);
  fireEvent.change(screen.getByLabelText(/^Ключ доступа/), { target: { value: '   ' } });
  await userEvent.click(screen.getByRole('button', { name: 'Выполнить' }));
  expect(screen.getByRole('alert')).toHaveTextContent('Введите ключ доступа');
  expect(mockFetch).not.toHaveBeenCalled();
});

it.each([
  [401, '{"message":"Unauthorized"}'],
  [409, '{"message":"Duplicate event"}'],
  [502, 'Bad Gateway'],
] as const)('shows HTTP %s and its response body on failure', async (status, body) => {
  mockFetch.mockResolvedValue(response(status, body));
  render(<DebugTab />);
  fillRequest('{}');
  await userEvent.click(screen.getByRole('button', { name: 'Выполнить' }));
  expect(await screen.findByText(`HTTP ${status}`)).toBeInTheDocument();
  expect(screen.getByLabelText('Тело ответа')).toHaveTextContent(body.includes('{') ? JSON.parse(body).message : body);
  expect(screen.getByRole('button', { name: 'Выполнить' })).toBeEnabled();
});

it('blocks repeat submission while pending and permits retry after a network error', async () => {
  let rejectRequest!: (error: Error) => void;
  mockFetch.mockReturnValueOnce(new Promise((_, reject) => { rejectRequest = reject; }));
  render(<DebugTab />);
  fillRequest('{}');
  const submit = screen.getByRole('button', { name: 'Выполнить' });
  await userEvent.click(submit);
  expect(submit).toBeDisabled();
  expect(screen.getByLabelText(/^Тело запроса/)).toBeDisabled();
  await userEvent.click(submit);
  expect(mockFetch).toHaveBeenCalledTimes(1);
  await act(async () => rejectRequest(new TypeError('Failed to fetch')));
  expect(screen.getByRole('alert')).toHaveTextContent('Не удалось выполнить запрос');
  expect(submit).toBeEnabled();
  mockFetch.mockResolvedValueOnce(response(201, '{"id":43,"status":"NEW"}'));
  await userEvent.click(submit);
  expect(await screen.findByText('HTTP 201')).toBeInTheDocument();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});
