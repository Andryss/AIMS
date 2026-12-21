import React from 'react';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import * as api from '../api/client';
import { mockEquipment } from '../test/testData';
import { EquipmentResponse } from '../types';
import { EquipmentPicker } from './EquipmentPicker';

jest.mock('../api/client');
const listEquipment = api.listEquipment as jest.MockedFunction<typeof api.listEquipment>;

function Picker({ initial }: { initial?: boolean }) {
  const [selected, setSelected] = React.useState(new Map<number, EquipmentResponse>(initial ? [[1, mockEquipment()]] : []));
  return <EquipmentPicker token="tok" type="NEURALYZER" quantity={2} selected={selected}
    setSelected={setSelected} submitting={false} />;
}

beforeEach(() => {
  jest.clearAllMocks();
  listEquipment.mockResolvedValue({ items: [mockEquipment()], page: 0, size: 10, totalElements: 1, totalPages: 1 });
});

it('keeps selections when searching another page and permits removing them', async () => {
  render(<Picker />);
  fireEvent.change(screen.getByLabelText('Поиск оборудования'), { target: { value: 'SN-001' } });
  await userEvent.click(await screen.findByRole('button', { name: 'Добавить SN-001' }));
  listEquipment.mockResolvedValue({ items: [mockEquipment({ id: 2, serialNumber: 'SN-002' })],
    page: 0, size: 10, totalElements: 1, totalPages: 1 });
  fireEvent.change(screen.getByLabelText('Поиск оборудования'), { target: { value: '002' } });
  await screen.findByRole('button', { name: 'Добавить SN-002' });
  const selected = screen.getByRole('region', { name: 'Выбранное оборудование' });
  expect(within(selected).getByText(/SN-001/)).toBeInTheDocument();
  await userEvent.click(within(selected).getByRole('button', { name: 'Убрать SN-001' }));
  expect(within(selected).queryByText(/SN-001/)).not.toBeInTheDocument();
});

it('keeps selected items below search and prevents duplicates across searches', async () => {
  render(<Picker />);
  fireEvent.change(screen.getByLabelText('Поиск оборудования'), { target: { value: 'SN' } });
  await userEvent.click(await screen.findByRole('button', { name: 'Добавить SN-001' }));
  expect(screen.queryByRole('button', { name: 'Добавить SN-001' })).not.toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Поиск оборудования'), { target: { value: '' } });
  const selected = screen.getByRole('region', { name: 'Выбранное оборудование' });
  expect(within(selected).getByText(/SN-001/)).toBeInTheDocument();
  expect(screen.getByLabelText('Поиск оборудования').compareDocumentPosition(selected) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  await userEvent.click(within(selected).getByRole('button', { name: 'Убрать SN-001' }));
  expect(within(selected).queryByText(/SN-001/)).not.toBeInTheDocument();
});

it('ignores an older search response after the query has changed', async () => {
  let resolveOld!: (value: Awaited<ReturnType<typeof api.listEquipment>>) => void;
  listEquipment.mockResolvedValueOnce({ items: [], page: 0, size: 10, totalElements: 0, totalPages: 0 })
    .mockImplementationOnce(() => new Promise((resolve) => { resolveOld = resolve; }))
    .mockResolvedValue({ items: [mockEquipment({ id: 2, serialNumber: 'SN-002' })],
      page: 0, size: 10, totalElements: 1, totalPages: 1 });
  render(<Picker />);
  fireEvent.change(screen.getByLabelText('Поиск оборудования'), { target: { value: 'old' } });
  await waitFor(() => expect(listEquipment).toHaveBeenCalledWith('tok', expect.objectContaining({ q: 'old' })));
  fireEvent.change(screen.getByLabelText('Поиск оборудования'), { target: { value: 'new' } });
  await screen.findByRole('button', { name: 'Добавить SN-002' });
  await act(async () => resolveOld({ items: [mockEquipment()], page: 0, size: 10, totalElements: 1, totalPages: 1 }));
  expect(screen.queryByRole('button', { name: 'Добавить SN-001' })).not.toBeInTheDocument();
});

it('allows retrying a failed search without losing the selected items', async () => {
  listEquipment.mockRejectedValueOnce(new Error('Нет соединения'));
  render(<Picker initial />);
  expect(await screen.findByRole('alert')).toHaveTextContent('Нет соединения');
  await userEvent.click(screen.getByRole('button', { name: 'Обновить доступность' }));
  await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument());
  expect(within(screen.getByRole('region', { name: 'Выбранное оборудование' })).getByText(/SN-001/)).toBeInTheDocument();
});
