import React from 'react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { NotificationContent } from './NotificationContent';
import { NotificationItem } from '../types';

const item = (relatedEntities: string[]): NotificationItem => ({ id: 1, message: 'Новый внешний алерт',
  read: false, relatedEntities, createdAt: '2026-12-08T10:00:00Z' });

it('offers one monitoring-list action for one or more monitoring alert references', async () => {
  const navigate = jest.fn();
  render(<NotificationContent item={item(['MONITORING_ALERT:42', ' MONITORING_ALERT:43 ', 'MONITORING_ALERT:42'])}
    entityNavigation={{ MONITORING_ALERT: navigate }} />);
  expect(screen.getAllByRole('button', { name: 'Входящие алерты' })).toHaveLength(1);
  await userEvent.click(screen.getByRole('button', { name: 'Входящие алерты' }));
  expect(navigate).toHaveBeenCalledTimes(1);
});

it('keeps incident and monitoring navigation available independently', () => {
  render(<NotificationContent item={item(['INCIDENT:37', 'MONITORING_ALERT:42'])}
    entityNavigation={{ INCIDENT: jest.fn(), MONITORING_ALERT: jest.fn() }} />);
  expect(screen.getByRole('button', { name: 'Инцидент №37' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Входящие алерты' })).toBeInTheDocument();
});

it.each(['MONITORING_ALERT:0', 'MONITORING_ALERT:-1', 'MONITORING_ALERT:abc', 'OTHER:42'])
('does not offer monitoring navigation for the malformed or unrelated reference %s', (ref) => {
  render(<NotificationContent item={item([ref])} entityNavigation={{ MONITORING_ALERT: jest.fn() }} />);
  expect(screen.queryByRole('button', { name: 'Входящие алерты' })).not.toBeInTheDocument();
});

it('omits monitoring navigation without the permitted action callback', () => {
  render(<NotificationContent item={item(['MONITORING_ALERT:42'])} />);
  expect(screen.getByText('Новый внешний алерт')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Входящие алерты' })).not.toBeInTheDocument();
});
