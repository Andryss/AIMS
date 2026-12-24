import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import * as api from '../api/client';
import { mockEquipment, mockEquipmentMovement } from '../test/testData';
import { EquipmentMovementEditorModal } from './EquipmentMovementEditorModal';

jest.mock('../api/client');
const listEquipment = api.listEquipment as jest.MockedFunction<typeof api.listEquipment>;
const createMovement = api.createEquipmentMovement as jest.MockedFunction<typeof api.createEquipmentMovement>;
const updateMovement = api.updateEquipmentMovement as jest.MockedFunction<typeof api.updateEquipmentMovement>;
const props = { token: 'tok', open: true, incidentId: 1, onClose: jest.fn(), onSaved: jest.fn() };

beforeEach(() => {
  jest.clearAllMocks();
  listEquipment.mockResolvedValue({ items: [mockEquipment()], page: 0, size: 10, totalElements: 1, totalPages: 1 });
  createMovement.mockResolvedValue(mockEquipmentMovement());
  updateMovement.mockResolvedValue(mockEquipmentMovement());
});

it('creates demand exceeding stock without looking up items or a recipient', async () => {
  render(<EquipmentMovementEditorModal {...props} />);
  expect(screen.queryByLabelText(/Получатель|Поиск оборудования/)).not.toBeInTheDocument();
  await userEvent.selectOptions(screen.getByLabelText(/Тип оборудования/), 'NEUTRALIZER');
  fireEvent.change(screen.getByLabelText(/Количество/), { target: { value: '5' } });
  fireEvent.change(screen.getByLabelText('Комментарий'), { target: { value: '  Для обследования  ' } });
  await userEvent.click(screen.getByRole('button', { name: 'Создать заявку' }));
  await waitFor(() => expect(createMovement).toHaveBeenCalledWith('tok', {
    operation: 'ISSUE', incidentId: 1, equipmentType: 'NEUTRALIZER', quantity: 5, comment: 'Для обследования',
  }));
  expect(listEquipment).not.toHaveBeenCalled();
});

it('prefills type and quantity and preserves the form on failure', async () => {
  updateMovement.mockRejectedValue(new Error('Ошибка сохранения'));
  const movement = mockEquipmentMovement({ equipmentType: 'NEURALYZER', quantity: 3, equipment: [] });
  render(<EquipmentMovementEditorModal {...props} movement={movement} />);
  expect(screen.getByLabelText(/Тип оборудования/)).toHaveValue('NEURALYZER');
  expect(screen.getByLabelText(/Количество/)).toHaveValue(3);
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Ошибка сохранения');
  expect(screen.getByLabelText('Комментарий')).toHaveValue('Обследование склада');
  expect(screen.getByLabelText(/Количество/)).toHaveValue(3);
  expect(props.onClose).not.toHaveBeenCalled();
});

it('returns a subset of the equipment still held under this exact issue', async () => {
  const issue = mockEquipmentMovement({ status: 'COMPLETED', equipment: [
    mockEquipment({ status: 'ISSUED', holderUserId: 3, currentIssueMovementId: 7 }),
    mockEquipment({ id: 2, serialNumber: 'RETURNED-002' }),
    mockEquipment({ id: 3, serialNumber: 'REISSUED-003', status: 'ISSUED', currentIssueMovementId: 9 }),
  ] });
  (api.getEquipmentMovement as jest.Mock).mockResolvedValue(issue);
  render(<EquipmentMovementEditorModal {...props} sourceIssue={issue} />);
  fireEvent.change(screen.getByLabelText('Поиск оборудования'), { target: { value: '00' } });
  const add = await screen.findByRole('button', { name: 'Добавить SN-001' });
  expect(screen.queryByRole('button', { name: /Добавить RETURNED-002|Добавить REISSUED-003/ })).not.toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Создать заявку' }));
  expect(screen.getByRole('alert')).toHaveTextContent('Выберите оборудование');
  await userEvent.click(add);
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Создать заявку' }));
  await waitFor(() => expect(createMovement).toHaveBeenCalledWith('tok', {
    operation: 'RETURN', sourceIssueMovementId: 7, incidentId: 1, equipmentIds: [1],
  }));
});

it('clears the issue error before resubmission once both type and quantity are valid', async () => {
  render(<EquipmentMovementEditorModal {...props} />);
  const type = screen.getByLabelText(/Тип оборудования/);
  const quantity = screen.getByLabelText(/Количество/);
  const submit = screen.getByRole('button', { name: 'Создать заявку' });
  const message = 'Укажите тип оборудования и целое положительное количество';

  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  await userEvent.click(submit);
  expect(screen.getByRole('alert')).toHaveTextContent(message);
  await userEvent.selectOptions(type, 'NEURALYZER');
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();

  fireEvent.change(quantity, { target: { value: '0' } });
  await userEvent.click(submit);
  expect(screen.getByRole('alert')).toHaveTextContent(message);
  fireEvent.change(quantity, { target: { value: '1.5' } });
  expect(screen.getByRole('alert')).toHaveTextContent(message);
  await userEvent.click(submit);
  expect(screen.getByRole('alert')).toHaveTextContent(message);
  fireEvent.change(quantity, { target: { value: '1' } });
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  expect(createMovement).not.toHaveBeenCalled();
});

it('validates demand and prevents closing while submitting', async () => {
  createMovement.mockImplementation(() => new Promise(() => {}));
  render(<EquipmentMovementEditorModal {...props} />);
  const submit = screen.getByRole('button', { name: 'Создать заявку' });
  await userEvent.click(submit);
  expect(screen.getByRole('alert')).toHaveTextContent('Укажите тип оборудования');
  await userEvent.selectOptions(screen.getByLabelText(/Тип оборудования/), 'NEURALYZER');
  for (const value of ['', '0', '-1', '1.5', '2147483648']) {
    fireEvent.change(screen.getByLabelText(/Количество/), { target: { value } });
    await userEvent.click(submit);
    expect(createMovement).not.toHaveBeenCalled();
  }
  fireEvent.change(screen.getByLabelText(/Количество/), { target: { value: '2' } });
  await userEvent.click(submit);
  expect(submit).toBeDisabled();
  await userEvent.keyboard('{Escape}');
  expect(props.onClose).not.toHaveBeenCalled();
});
