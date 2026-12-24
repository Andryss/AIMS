import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import * as api from '../api/client';
import { mockEquipment, mockEquipmentMovement } from '../test/testData';
import { EquipmentMovementStatus } from '../types';
import { EquipmentMovementStatusSelect } from './EquipmentMovementStatusSelect';

jest.mock('../api/client');
beforeEach(() => jest.clearAllMocks());

it.each([
  ['PENDING', false, 1, ['Отменена']],
  ['PENDING', false, 9, []],
  ['PENDING', true, 9, ['Обрабатывается', 'Отменена', 'Отклонена']],
  ['PROCESSING', true, 9, ['Выполнена', 'Отменена', 'Отклонена']],
  ['COMPLETED', true, 1, []],
  ['CANCELLED', true, 1, []],
  ['REJECTED', true, 1, []],
] as const)('allows actions for status=%s process=%s user=%s', (status, canProcess, currentUserId, labels) => {
  render(<EquipmentMovementStatusSelect token="tok" movement={mockEquipmentMovement({ status })}
    canCreate canProcess={canProcess} currentUserId={currentUserId} onChanged={jest.fn()} />);
  expect(screen.queryAllByRole('combobox')).toHaveLength(labels.length > 0 ? 1 : 0);
  expect(screen.queryAllByRole('option').slice(1).map((option) => option.textContent)).toEqual(labels);
});

it.each(['CANCELLED', 'REJECTED'] as EquipmentMovementStatus[])('requires a reason for %s', async (target) => {
  (api.changeEquipmentMovementStatus as jest.Mock).mockResolvedValue(mockEquipmentMovement({ status: target }));
  const onChanged = jest.fn();
  render(<EquipmentMovementStatusSelect token="tok" movement={mockEquipmentMovement()}
    canCreate canProcess currentUserId={1} onChanged={onChanged} />);
  fireEvent.change(screen.getByRole('combobox'), { target: { value: target } });
  fireEvent.change(screen.getByLabelText(/Причина/), { target: { value: '   ' } });
  await userEvent.click(screen.getByRole('button', { name: 'Подтвердить' }));
  expect(api.changeEquipmentMovementStatus).not.toHaveBeenCalled();
  expect(screen.getByRole('alert')).toHaveTextContent('Укажите причину');
  fireEvent.change(screen.getByLabelText(/Причина/), { target: { value: '  Не требуется  ' } });
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Подтвердить' }));
  await waitFor(() => expect(api.changeEquipmentMovementStatus).toHaveBeenCalledWith('tok', 7,
    { status: target, comment: 'Не требуется' }));
  expect(onChanged).toHaveBeenCalled();
});

it('records the actual recipient only when the storekeeper confirms an issue', async () => {
  const onChanged = jest.fn();
  (api.listEquipment as jest.Mock).mockResolvedValue({ items: [mockEquipment()], totalPages: 1 });
  (api.searchUsers as jest.Mock).mockResolvedValue({ items: [{ id: 3, login: 'agent' }] });
  (api.changeEquipmentMovementStatus as jest.Mock).mockResolvedValue(mockEquipmentMovement({ status: 'COMPLETED' }));
  render(<EquipmentMovementStatusSelect token="tok" movement={mockEquipmentMovement({ status: 'PROCESSING', equipmentType: 'NEURALYZER', quantity: 1, equipment: [] })}
    canCreate canProcess currentUserId={9} onChanged={onChanged} />);
  await userEvent.selectOptions(screen.getByRole('combobox'), 'COMPLETED');
  expect(screen.getByRole('button', { name: 'Выдать' })).toBeDisabled();
  fireEvent.change(screen.getByLabelText(/Получатель/), { target: { value: 'ag' } });
  await userEvent.click(await screen.findByRole('button', { name: 'agent' }));
  expect(screen.getByRole('button', { name: 'Выдать' })).toBeDisabled();
  await userEvent.click(await screen.findByRole('button', { name: 'Добавить SN-001' }));
  expect(api.listEquipment).toHaveBeenCalledWith('tok', expect.objectContaining({ type: 'NEURALYZER', status: 'AVAILABLE' }));
  await userEvent.click(screen.getByRole('button', { name: 'Выдать' }));
  await waitFor(() => expect(onChanged).toHaveBeenCalled());
  expect(api.changeEquipmentMovementStatus).toHaveBeenCalledWith('tok', 7, { status: 'COMPLETED', recipientUserId: 3, equipmentIds: [1] });
});

it('completes returns using the original issue without choosing a recipient', async () => {
  const onChanged = jest.fn();
  const movement = mockEquipmentMovement({ status: 'PROCESSING', operation: 'RETURN', sourceIssueMovementId: 1 });
  (api.changeEquipmentMovementStatus as jest.Mock).mockResolvedValue({ ...movement, status: 'COMPLETED' });
  render(<EquipmentMovementStatusSelect token="tok" movement={movement}
    canCreate canProcess currentUserId={9} onChanged={onChanged} />);
  await userEvent.selectOptions(screen.getByRole('combobox'), 'COMPLETED');
  await waitFor(() => expect(onChanged).toHaveBeenCalled());
  expect(api.changeEquipmentMovementStatus).toHaveBeenCalledWith('tok', 7, { status: 'COMPLETED' });
});
