import React, { useState } from 'react';
import { act, fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { NotificationItem } from '../types';
import { NotificationToasts } from './NotificationToasts';

const notification = (id: number): NotificationItem => ({ id, message: `Сообщение ${id}`, read: false,
  relatedEntities: ['INCIDENT:37'], createdAt: '2026-12-07T12:00:00Z' });
const onRead = jest.fn(async (_id: number) => {});
const navigate = jest.fn();
function Harness({ count = 1, allowNavigation = true }) {
  const [items, setItems] = useState(Array.from({ length: count }, (_, n) => notification(n + 1)));
  return <NotificationToasts items={items} onRead={onRead}
    onDismiss={(id) => setItems((previous) => previous.filter((n) => n.id !== id))}
    entityNavigation={{ INCIDENT: allowNavigation ? navigate : undefined }} />;
}
const tick = (ms: number) => act(() => { jest.advanceTimersByTime(ms); });
beforeEach(() => {
  jest.useFakeTimers(); jest.clearAllMocks();
  jest.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible');
});
afterEach(() => { jest.useRealTimers(); jest.restoreAllMocks(); });

it('keeps the live region mounted before and after the first notification for screen readers', () => {
  const dismiss = jest.fn();
  const view = render(<NotificationToasts items={[]} onRead={onRead} onDismiss={dismiss} />);
  const region = screen.getByRole('region', { name: 'Новые уведомления' });
  expect(region).toBeEmptyDOMElement();
  view.rerender(<NotificationToasts items={[notification(1)]} onRead={onRead} onDismiss={dismiss} />);
  expect(screen.getByRole('region', { name: 'Новые уведомления' })).toBe(region);
  expect(region).toHaveTextContent('Сообщение 1');
});

it('announces new messages inside the tab without moving keyboard focus', async () => {
  const dismiss = jest.fn();
  const view = render(<><button type="button">Текущая работа</button>
    <NotificationToasts items={[]} onRead={onRead} onDismiss={dismiss} /></>);
  await userEvent.click(screen.getByRole('button', { name: 'Текущая работа' }));
  view.rerender(<><button type="button">Текущая работа</button>
    <NotificationToasts items={[notification(1)]} onRead={onRead} onDismiss={dismiss} /></>);
  expect(screen.getByRole('region', { name: 'Новые уведомления' })).toHaveAttribute('aria-live', 'polite');
  expect(screen.getByText('Сообщение 1')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Текущая работа' })).toHaveFocus();
});

it('dismisses a card without marking the notification read', async () => {
  render(<Harness />);
  await userEvent.click(screen.getByRole('button', { name: 'Закрыть уведомление' }));
  expect(screen.queryByText('Сообщение 1')).not.toBeInTheDocument();
  expect(onRead).not.toHaveBeenCalled();
});

it('expires a card after twenty seconds without marking it read', () => {
  render(<Harness />);
  tick(19999);
  expect(screen.getByText('Сообщение 1')).toBeInTheDocument();
  tick(1);
  expect(screen.queryByText('Сообщение 1')).not.toBeInTheDocument();
  expect(onRead).not.toHaveBeenCalled();
});

it('queues beyond three cards and gives a promoted card its full display time', async () => {
  render(<Harness count={4} />);
  expect(screen.getAllByRole('article').map((card) => card.getAttribute('aria-label')))
    .toEqual(['Уведомление 1', 'Уведомление 2', 'Уведомление 3']);
  expect(screen.queryByText('Сообщение 4')).not.toBeInTheDocument();
  tick(2000);
  await userEvent.click(within(screen.getByRole('article', { name: 'Уведомление 1' }))
    .getByRole('button', { name: 'Закрыть уведомление' }));
  expect(screen.getByText('Сообщение 4')).toBeInTheDocument();
  expect(screen.getAllByRole('article').map((card) => card.getAttribute('aria-label')))
    .toEqual(['Уведомление 2', 'Уведомление 3', 'Уведомление 4']);
  tick(19999);
  expect(screen.getByText('Сообщение 4')).toBeInTheDocument();
  tick(1);
  expect(screen.queryByText('Сообщение 4')).not.toBeInTheDocument();
});

it('preserves the remaining display time while hovered', () => {
  render(<Harness />);
  tick(3000);
  fireEvent.mouseEnter(screen.getByRole('article', { name: 'Уведомление 1' }));
  tick(25000);
  expect(screen.getByText('Сообщение 1')).toBeInTheDocument();
  fireEvent.mouseLeave(screen.getByRole('article', { name: 'Уведомление 1' }));
  tick(16999);
  expect(screen.getByText('Сообщение 1')).toBeInTheDocument();
  tick(1);
  expect(screen.queryByText('Сообщение 1')).not.toBeInTheDocument();
});

it('keeps a focused card available for keyboard navigation', () => {
  render(<Harness />);
  const button = screen.getByRole('button', { name: 'Инцидент №37' });
  act(() => button.focus());
  tick(30000);
  expect(button).toHaveFocus();
  act(() => button.blur());
  tick(20000);
  expect(screen.queryByText('Сообщение 1')).not.toBeInTheDocument();
});

it('pauses expiry while the tab is hidden', () => {
  render(<Harness />);
  tick(3000);
  jest.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden');
  act(() => document.dispatchEvent(new Event('visibilitychange')));
  tick(30000);
  jest.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible');
  act(() => document.dispatchEvent(new Event('visibilitychange')));
  expect(screen.getByText('Сообщение 1')).toBeInTheDocument();
  tick(17000);
  expect(screen.queryByText('Сообщение 1')).not.toBeInTheDocument();
});

it('marks a notification read and opens its incident on explicit navigation', async () => {
  render(<Harness />);
  await userEvent.click(screen.getByRole('button', { name: 'Инцидент №37' }));
  expect(onRead).toHaveBeenCalledWith(1);
  expect(navigate).toHaveBeenCalledWith(37);
  expect(screen.queryByText('Сообщение 1')).not.toBeInTheDocument();
});

it('does not expose incident navigation to a role without incident access', () => {
  render(<Harness allowNavigation={false} />);
  expect(screen.getByText('Сообщение 1')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Инцидент №37' })).not.toBeInTheDocument();
});

it('shows the list message and incident actions without a generic title or receipt time', () => {
  render(<NotificationToasts items={[{ ...notification(1),
    message: 'По инциденту №37 требуется повторный анализ', relatedEntities: ['INCIDENT:37', 'INCIDENT:38'] }]}
  onRead={onRead} onDismiss={jest.fn()} entityNavigation={{ INCIDENT: navigate }} />);
  expect(screen.getByText('По инциденту №37 требуется повторный анализ')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Инцидент №37' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Инцидент №38' })).toBeInTheDocument();
  expect(screen.queryByText('Новое уведомление')).not.toBeInTheDocument();
  expect(screen.queryByRole('time')).not.toBeInTheDocument();
});

it('shows the remaining lifetime and pauses the countdown along with automatic hiding', () => {
  render(<Harness />);
  const progress = screen.getByRole('progressbar', { name: 'До скрытия уведомления' });
  expect(progress).toHaveAttribute('aria-valuemax', '20');
  expect(progress).toHaveAttribute('aria-valuenow', '20');
  tick(5000);
  expect(progress).toHaveAttribute('aria-valuenow', '15');
  fireEvent.mouseEnter(screen.getByRole('article', { name: 'Уведомление 1' }));
  tick(25000);
  expect(progress).toHaveAttribute('aria-valuenow', '15');
  fireEvent.mouseLeave(screen.getByRole('article', { name: 'Уведомление 1' }));
  tick(14999);
  expect(screen.getByText('Сообщение 1')).toBeInTheDocument();
  tick(1);
  expect(screen.queryByText('Сообщение 1')).not.toBeInTheDocument();
  expect(onRead).not.toHaveBeenCalled();
});
