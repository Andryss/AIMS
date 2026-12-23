import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import * as api from '../api/client';
import { useNotifications } from '../hooks/useNotifications';
import { NotificationItem } from '../types';
import { mockNotificationList } from '../test/testData';
import { NotificationsPanel } from './NotificationsPanel';

jest.mock('../api/client');

const list = api.listNotifications as jest.MockedFunction<typeof api.listNotifications>;
const count = api.getUnreadNotificationsCount as jest.MockedFunction<typeof api.getUnreadNotificationsCount>;
const markRead = api.markNotificationRead as jest.MockedFunction<typeof api.markNotificationRead>;
const onClose = jest.fn();
const navigate = jest.fn();
let serverItems: NotificationItem[];
function Panel({ open = true }: { open?: boolean }) {
  const notifications = useNotifications('tok');
  return <NotificationsPanel notifications={notifications} open={open}
    onClose={onClose} entityNavigation={{ INCIDENT: navigate }} />;
}

beforeEach(() => {
  jest.resetAllMocks();
  serverItems = [{ id: 7, message: 'Новый инцидент', read: false,
    createdAt: '2025-06-01T12:00:00Z', relatedEntities: ['INCIDENT:42'] }];
  list.mockImplementation(async () => mockNotificationList({ items: serverItems,
    totalElements: serverItems.length, totalPages: 1 }));
  count.mockImplementation(async () => ({ count: serverItems.filter((n) => !n.read).length }));
  markRead.mockImplementation(async (_token, id) => {
    serverItems = serverItems.map((n) => n.id === id ? { ...n, read: true } : n);
  });
});

it('does not render a closed panel', async () => {
  const { container } = render(<Panel open={false} />);
  await waitFor(() => expect(count).toHaveBeenCalled());
  expect(container).toBeEmptyDOMElement();
});

it('renders the shared notification list and its date', async () => {
  render(<Panel />);
  expect(await screen.findByText('Новый инцидент')).toBeInTheDocument();
  expect(screen.getByRole('time')).toHaveTextContent(/01\.06/);
  expect(screen.getByRole('time')).toHaveAttribute('dateTime', '2025-06-01T12:00:00Z');
});

it('ignores a click on an already read notification', async () => {
  serverItems = [{ ...serverItems[0], read: true }];
  render(<Panel />);
  await userEvent.click(await screen.findByText('Новый инцидент'));
  expect(markRead).not.toHaveBeenCalled();
});

it('marks a notification read and updates its interaction state', async () => {
  render(<Panel />);
  const message = await screen.findByText('Новый инцидент');
  await userEvent.click(message);
  await waitFor(() => expect(screen.queryByRole('button', { name: /Новый инцидент/ })).not.toBeInTheDocument());
  await waitFor(() => expect(screen.getByRole('listitem')).not.toHaveAttribute('aria-disabled', 'true'));
  expect(markRead).toHaveBeenCalledWith('tok', 7);
});

it('opens an incident and marks the linked notification read', async () => {
  render(<Panel />);
  await userEvent.click(await screen.findByRole('button', { name: 'Инцидент №42' }));
  await waitFor(() => expect(screen.getByRole('listitem')).not.toHaveAttribute('aria-disabled', 'true'));
  expect(navigate).toHaveBeenCalledWith(42);
  expect(markRead).toHaveBeenCalledWith('tok', 7);
});

it('keeps incident navigation enabled after reading the notification', async () => {
  serverItems = [{ ...serverItems[0], read: true }];
  render(<Panel />);
  const button = await screen.findByRole('button', { name: 'Инцидент №42' });
  expect(button).toBeEnabled();
  expect(screen.getByRole('listitem')).not.toHaveAttribute('aria-disabled', 'true');
  await userEvent.click(button);
  expect(navigate).toHaveBeenCalledWith(42);
  expect(markRead).not.toHaveBeenCalled();
});

it('shows a loading error inside the panel', async () => {
  list.mockRejectedValue(new Error('Load failed'));
  render(<Panel />);
  expect(await screen.findByRole('alert')).toHaveTextContent('Load failed');
});

it('shows a failed read without changing the unread item', async () => {
  markRead.mockRejectedValueOnce(new Error('Mark failed'));
  render(<Panel />);
  await userEvent.click(await screen.findByText('Новый инцидент'));
  expect(await screen.findByRole('alert')).toHaveTextContent('Mark failed');
  expect(screen.getByRole('button', { name: /Новый инцидент/ })).toBeInTheDocument();
});

it('closes on an outside click', async () => {
  render(<div><button type="button">Outside</button><Panel /></div>);
  await screen.findByText('Новый инцидент');
  await userEvent.click(screen.getByRole('button', { name: 'Outside' }));
  expect(onClose).toHaveBeenCalled();
});
