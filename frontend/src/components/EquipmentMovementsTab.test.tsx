import React from 'react';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Link, MemoryRouter, Route, Routes } from 'react-router-dom';
import * as api from '../api/client';
import { mockEquipment, mockEquipmentMovement, mockIncident, mockTender } from '../test/testData';
import { EquipmentMovementsTab } from './EquipmentMovementsTab';
import { EquipmentMovementDetailPage } from './EquipmentMovementDetailPage';

jest.mock('../api/client');
const listMovements = api.listEquipmentMovements as jest.MockedFunction<typeof api.listEquipmentMovements>;
const getMovement = api.getEquipmentMovement as jest.MockedFunction<typeof api.getEquipmentMovement>;
const movement = mockEquipmentMovement({ equipmentType: 'NEURALYZER', quantity: 5, equipment: [], responsibleUserId: null });

function renderAt(path = '/equipment-movements', canProcess = true, currentUserId = 1) {
  return render(<MemoryRouter initialEntries={[path]}><Routes>
    <Route path="/equipment-movements" element={<EquipmentMovementsTab token="tok" />} />
    <Route path="/equipment-movements/:id" element={<EquipmentMovementDetailPage token="tok" canCreate
      canProcess={canProcess} canCreateTenders canReadTenders currentUserId={currentUserId} canReadEquipment />} />
  </Routes></MemoryRouter>);
}

beforeEach(() => {
  jest.clearAllMocks();
  listMovements.mockResolvedValue({ items: [movement], page: 0, size: 10, totalElements: 1, totalPages: 1 });
  getMovement.mockResolvedValue(movement);
  (api.listEquipment as jest.Mock).mockResolvedValue({ items: [], totalElements: 3 });
  (api.listTenders as jest.Mock).mockResolvedValue({ items: [], totalPages: 0 });
  (api.getIncident as jest.Mock).mockResolvedValue(mockIncident());
  (api.getEquipment as jest.Mock).mockResolvedValue(mockEquipment());
  (api.batchUsers as jest.Mock).mockResolvedValue({ items: [{ id: 1, login: 'operator' }, { id: 3, login: 'agent' }] });
  (api.listEquipmentMovementHistory as jest.Mock).mockResolvedValue({ items: [], page: 0, size: 10,
    totalElements: 0, totalPages: 0 });
});

it('opens a movement card and preserves list filters on return', async () => {
  listMovements.mockResolvedValue({ items: [movement], page: 1, size: 10, totalElements: 12, totalPages: 2 });
  renderAt('/equipment-movements?status=PENDING&page=1');
  await userEvent.click(await screen.findByRole('link', { name: 'Заявка #7' }));
  expect(await screen.findByRole('heading', { name: 'Заявка #7 — Выдача' })).toBeInTheDocument();
  expect(screen.getByText('Нейралайзер')).toBeInTheDocument();
  expect(screen.getByText('5')).toBeInTheDocument();
  await userEvent.click(screen.getByRole('link', { name: /К списку/ }));
  await screen.findByRole('link', { name: 'Заявка #7' });
  expect(listMovements).toHaveBeenLastCalledWith('tok', expect.objectContaining({ status: 'PENDING', page: 1 }));
});

it('filters movement status and operation', async () => {
  renderAt();
  await screen.findByRole('link', { name: 'Заявка #7' });
  fireEvent.change(screen.getByLabelText('Статус'), { target: { value: 'PROCESSING' } });
  fireEvent.change(screen.getByLabelText('Операция'), { target: { value: 'RETURN' } });
  await waitFor(() => expect(listMovements).toHaveBeenLastCalledWith('tok', expect.objectContaining({
    status: 'PROCESSING', operation: 'RETURN', page: 0,
  })));
});

it('shows request authors and equipment quantity', async () => {
  renderAt();
  expect(await screen.findByRole('img', { name: 'Аватар operator' })).toBeInTheDocument();
  expect(screen.getByRole('columnheader', { name: 'Автор' })).toBeInTheDocument();
  expect(screen.getByRole('columnheader', { name: 'Количество оборудования' })).toBeInTheDocument();
});

it('places request history in the bottom history tab', async () => {
  renderAt('/equipment-movements/7');
  await screen.findByRole('heading', { name: 'Заявка #7 — Выдача' });
  expect(screen.getByRole('tab', { name: 'История' })).toHaveAttribute('aria-selected', 'true');
  expect(screen.getByRole('tabpanel', { name: 'История' })).toBeInTheDocument();
});

it('ignores unsupported enum filters in the URL', async () => {
  renderAt('/equipment-movements?status=constructor&operation=toString');
  await screen.findByRole('link', { name: 'Заявка #7' });
  expect(listMovements).toHaveBeenCalledWith('tok', expect.objectContaining({ status: undefined, operation: undefined }));
});

it.each([
  [1, false, true], [9, false, false], [9, true, true],
])('shows pending edit for user=%s process=%s', async (id, process, visible) => {
  renderAt('/equipment-movements/7', process, id);
  await screen.findByRole('heading', { name: 'Заявка #7 — Выдача' });
  expect(Boolean(screen.queryByRole('button', { name: 'Редактировать заявку' }))).toBe(visible);
});

it('links a tender for the shortfall to the movement and incident', async () => {
  getMovement.mockResolvedValue({ ...movement, status: 'PROCESSING' });
  (api.createTender as jest.Mock).mockResolvedValue(mockTender({ equipmentMovementId: 7 }));
  renderAt('/equipment-movements/7');
  await userEvent.click(await screen.findByRole('button', { name: 'Создать тендер' }));
  expect(api.listEquipment).toHaveBeenCalledWith('tok', expect.objectContaining({ type: 'NEURALYZER', status: 'AVAILABLE' }));
  expect(api.listTenders).toHaveBeenCalledWith('tok', expect.objectContaining({ equipmentMovementId: 7 }));
  expect(screen.getByLabelText(/Количество оборудования/)).toHaveValue(2);
  (api.listTenders as jest.Mock).mockResolvedValue({ items: [mockTender({ equipmentMovementId: 7 })], totalPages: 1 });
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  expect(api.createTender).toHaveBeenCalledWith('tok', expect.objectContaining({
    equipmentType: 'NEURALYZER', quantity: 2, incidentId: 1, equipmentMovementId: 7,
  }));
  expect(await screen.findByRole('link', { name: /Тендер #4/ })).toHaveAttribute('href', '/tenders/4');
});

it('lets the storekeeper reduce a processing issue without restarting it', async () => {
  const first = mockEquipment();
  const second = mockEquipment({ id: 2, serialNumber: 'SN-002' });
  getMovement.mockResolvedValue({ ...movement, status: 'PROCESSING', quantity: 2 });
  (api.listEquipment as jest.Mock).mockResolvedValue({ items: [first, second], totalElements: 2, totalPages: 1 });
  (api.changeEquipmentMovementStatus as jest.Mock).mockRejectedValueOnce(new Error('Экземпляр недоступен'));
  (api.updateEquipmentMovement as jest.Mock).mockResolvedValue(mockEquipmentMovement({
    ...movement, status: 'PROCESSING', quantity: 1,
  }));
  renderAt('/equipment-movements/7', true, 9);
  await userEvent.selectOptions(await screen.findByRole('combobox', { name: 'Статус заявки' }), 'COMPLETED');
  expect(screen.getByRole('button', { name: 'Выдать' })).toBeDisabled();
  (api.searchUsers as jest.Mock).mockResolvedValue({ items: [{ id: 3, login: 'agent' }] });
  fireEvent.change(screen.getByLabelText(/Получатель/), { target: { value: 'ag' } });
  await userEvent.click(await screen.findByRole('button', { name: 'agent' }));
  await userEvent.click(await screen.findByRole('button', { name: 'Добавить SN-001' }));
  expect(screen.getByRole('button', { name: 'Выдать' })).toBeDisabled();
  await userEvent.click(screen.getByRole('button', { name: 'Добавить SN-002' }));
  await userEvent.click(screen.getByRole('button', { name: 'Выдать' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Экземпляр недоступен');
  await userEvent.click(screen.getByRole('button', { name: 'Отмена' }));
  await userEvent.click(await screen.findByRole('button', { name: 'Редактировать заявку' }));
  fireEvent.change(screen.getByLabelText(/Количество/), { target: { value: '1' } });
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  expect(screen.getByRole('combobox', { name: 'Статус заявки' })).toHaveValue('PROCESSING');
  expect(api.updateEquipmentMovement).toHaveBeenCalledWith('tok', 7, expect.objectContaining({ quantity: 1 }));
  expect(screen.queryByText('SN-002')).not.toBeInTheDocument();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});

it.each([
  ['PROCESSING', false], ['COMPLETED', true], ['CANCELLED', true], ['REJECTED', true],
] as const)('locks editing for status=%s process=%s', async (status, canProcess) => {
  getMovement.mockResolvedValue(mockEquipmentMovement({ status }));
  renderAt('/equipment-movements/7', canProcess);
  await screen.findByRole('heading', { name: 'Заявка #7 — Выдача' });
  expect(screen.queryByRole('button', { name: 'Редактировать заявку' })).not.toBeInTheDocument();
});

it('offers partial return only for the outstanding equipment of a completed issue', async () => {
  getMovement.mockResolvedValue(mockEquipmentMovement({ status: 'COMPLETED', equipment: [mockEquipment({
    status: 'ISSUED', holderUserId: 3, currentIssueMovementId: 7,
  })] }));
  renderAt('/equipment-movements/7', false);
  await userEvent.click(await screen.findByRole('button', { name: 'Оформить возврат' }));
  expect(await screen.findByRole('dialog', { name: 'Заявка на возврат' })).toBeInTheDocument();
});

it('hides mutations for completed incidents and terminal movements', async () => {
  (api.getIncident as jest.Mock).mockResolvedValue(mockIncident({ status: 'EXECUTION_COMPLETED' }));
  renderAt('/equipment-movements/7');
  await screen.findByRole('heading', { name: 'Заявка #7 — Выдача' });
  expect(screen.queryByRole('combobox', { name: 'Статус заявки' })).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Редактировать заявку' })).not.toBeInTheDocument();
});

it.each(['0', 'abc'])('rejects invalid request id %s', async (id) => {
  renderAt(`/equipment-movements/${id}`);
  expect(await screen.findByRole('alert')).toHaveTextContent('Некорректный идентификатор заявки');
  expect(getMovement).not.toHaveBeenCalled();
});

it('ignores an old status response after navigating to another request', async () => {
  let resolveStatus!: (value: ReturnType<typeof mockEquipmentMovement>) => void;
  (api.changeEquipmentMovementStatus as jest.Mock).mockImplementation(() => new Promise((resolve) => { resolveStatus = resolve; }));
  getMovement.mockImplementation(async (_token, id) => mockEquipmentMovement({ id }));
  render(<MemoryRouter initialEntries={['/equipment-movements/7']}>
    <Link to="/equipment-movements/8">Другая заявка</Link>
    <Routes><Route path="/equipment-movements/:id" element={<EquipmentMovementDetailPage token="tok" canCreate
      canProcess currentUserId={1} canReadEquipment />} /></Routes>
  </MemoryRouter>);
  fireEvent.change(await screen.findByRole('combobox', { name: 'Статус заявки' }), { target: { value: 'PROCESSING' } });
  await userEvent.click(screen.getByRole('link', { name: 'Другая заявка' }));
  await screen.findByRole('heading', { name: 'Заявка #8 — Выдача' });
  await act(async () => resolveStatus(mockEquipmentMovement({ status: 'PROCESSING' })));
  expect(screen.getByRole('heading', { name: 'Заявка #8 — Выдача' })).toBeInTheDocument();
});

it('does not redirect a departed card when an old return creation completes', async () => {
  const issue = mockEquipmentMovement({ status: 'COMPLETED', equipment: [mockEquipment({
    status: 'ISSUED', holderUserId: 3, currentIssueMovementId: 7,
  })] });
  let resolveCreate!: (value: ReturnType<typeof mockEquipmentMovement>) => void;
  (api.createEquipmentMovement as jest.Mock).mockImplementation(() => new Promise((resolve) => { resolveCreate = resolve; }));
  getMovement.mockImplementation(async (_token, id) => id === 7 ? issue : mockEquipmentMovement({ id }));
  render(<MemoryRouter initialEntries={['/equipment-movements/7']}>
    <Link to="/equipment-movements/8">Другая заявка</Link>
    <Routes><Route path="/equipment-movements/:id" element={<EquipmentMovementDetailPage token="tok" canCreate
      canProcess currentUserId={1} canReadEquipment />} /></Routes>
  </MemoryRouter>);
  await userEvent.click(await screen.findByRole('button', { name: 'Оформить возврат' }));
  fireEvent.change(screen.getByLabelText('Поиск оборудования'), { target: { value: 'SN' } });
  await userEvent.click(await screen.findByRole('button', { name: 'Добавить SN-001' }));
  await userEvent.click(screen.getByRole('button', { name: 'Создать заявку' }));
  await userEvent.click(screen.getByRole('link', { name: 'Другая заявка' }));
  await screen.findByRole('heading', { name: 'Заявка #8 — Выдача' });
  await act(async () => resolveCreate(mockEquipmentMovement({ id: 9, operation: 'RETURN' })));
  expect(screen.getByRole('heading', { name: 'Заявка #8 — Выдача' })).toBeInTheDocument();
});

it('ignores an old card load after navigating to another request', async () => {
  let resolveOld!: (value: ReturnType<typeof mockEquipmentMovement>) => void;
  getMovement.mockImplementationOnce(() => new Promise((resolve) => { resolveOld = resolve; }))
    .mockResolvedValue(mockEquipmentMovement({ id: 8 }));
  render(<MemoryRouter initialEntries={['/equipment-movements/7']}>
    <Link to="/equipment-movements/8">Другая заявка</Link>
    <Routes><Route path="/equipment-movements/:id" element={<EquipmentMovementDetailPage token="tok" canCreate
      canProcess currentUserId={1} canReadEquipment />} /></Routes>
  </MemoryRouter>);
  await userEvent.click(screen.getByRole('link', { name: 'Другая заявка' }));
  await screen.findByRole('heading', { name: 'Заявка #8 — Выдача' });
  await act(async () => resolveOld(mockEquipmentMovement()));
  expect(screen.getByRole('heading', { name: 'Заявка #8 — Выдача' })).toBeInTheDocument();
});

it('shows a single shortage after taking a request into processing', async () => {
  (api.changeEquipmentMovementStatus as jest.Mock).mockResolvedValue({ ...movement, status: 'PROCESSING' });
  renderAt('/equipment-movements/7');
  await screen.findByText('Не хватает');
  expect(screen.queryByText('Доступно на складе')).not.toBeInTheDocument();
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Статус заявки' }), 'PROCESSING');
  await screen.findByRole('button', { name: 'Создать тендер' });
  expect(screen.getAllByText('Не хватает')).toHaveLength(1);
  expect(screen.getByText('2')).toBeInTheDocument();
  expect(screen.queryByText('Доступно на складе')).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Обновить остатки' })).not.toBeInTheDocument();
});

it('hides stock counts and keeps linked tenders when enough equipment is available', async () => {
  (api.changeEquipmentMovementStatus as jest.Mock).mockResolvedValue({ ...movement, status: 'PROCESSING' });
  (api.listTenders as jest.Mock).mockResolvedValue({
    items: [mockTender({ equipmentMovementId: 7, status: 'COMPLETED', equipmentType: 'NEUTRALIZER' })], totalPages: 1,
  });
  renderAt('/equipment-movements/7');
  await screen.findByText('Не хватает');
  (api.listEquipment as jest.Mock).mockResolvedValue({ items: [], totalElements: 1515 });
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Статус заявки' }), 'PROCESSING');
  await waitFor(() => expect(api.listEquipment).toHaveBeenCalledTimes(2));
  expect(screen.queryByText('1515')).not.toBeInTheDocument();
  expect(screen.queryByText('Не хватает')).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Создать тендер' })).not.toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Тендер #4' })).toBeInTheDocument();
  expect(screen.getByRole('listitem')).toHaveTextContent('Нейтрализатор');
});
