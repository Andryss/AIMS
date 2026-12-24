import React from 'react';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import * as api from '../api/client';
import { mockAlien, mockDetentionRequest } from '../test/testData';
import { DetentionRequestEditorModal } from './DetentionRequestEditorModal';

jest.mock('../api/client');
beforeEach(() => {
  jest.clearAllMocks();
  (api.getAlien as jest.Mock).mockResolvedValue(mockAlien());
  (api.searchAliens as jest.Mock).mockResolvedValue({ items: [mockAlien()] });
});

it('creates with the fixed incident and preselected species', async () => {
  (api.createDetentionRequest as jest.Mock).mockResolvedValue(mockDetentionRequest());
  const saved = jest.fn();
  render(<DetentionRequestEditorModal token="tok" open incidentId={8} initialAlienId={1}
    onClose={jest.fn()} onSaved={saved} />);
  expect(await screen.findByText('Слизень')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText(/Имя или обозначение/), { target: { value: '  Субъект 7  ' } });
  fireEvent.change(screen.getByLabelText(/Описание субъекта/), { target: { value: '  Задержан у вокзала  ' } });
  expect(screen.getByLabelText(/Инцидент-основание/)).toBeDisabled();
  expect(screen.queryByLabelText(/Дата прибытия/)).not.toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  expect(api.createDetentionRequest).toHaveBeenCalledWith('tok', { incidentId: 8, alienId: 1,
    subjectName: 'Субъект 7', subjectDescription: 'Задержан у вокзала', durationDays: 30 });
  await waitFor(() => expect(saved).toHaveBeenCalledTimes(1));
});

it('clears the subject error as soon as the detention request is valid, without submitting again', async () => {
  render(<DetentionRequestEditorModal token="tok" open incidentId={5} onClose={jest.fn()} onSaved={jest.fn()} />);
  const name = screen.getByLabelText(/Имя или обозначение/);
  fireEvent.change(name, { target: { value: '   ' } });
  fireEvent.change(screen.getByLabelText(/Описание субъекта/), { target: { value: 'Задержан на вокзале' } });
  fireEvent.change(screen.getByLabelText(/Срок заключения/), { target: { value: '7' } });
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  expect(screen.getByRole('alert')).toHaveTextContent('Заполните данные субъекта и укажите целый положительный срок');
  fireEvent.change(name, { target: { value: ' ' } });
  expect(screen.getByRole('alert')).toBeInTheDocument();
  fireEvent.change(name, { target: { value: 'Рон' } });
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  expect(api.createDetentionRequest).not.toHaveBeenCalled();
});

it('does not show a previous validation error when reopening or switching incidents', () => {
  const props = { token: 'tok', incidentId: 5, onClose: jest.fn(), onSaved: jest.fn() };
  const { rerender } = render(<DetentionRequestEditorModal {...props} open />);
  const submitInvalid = () => {
    fireEvent.change(screen.getByLabelText(/Имя или обозначение/), { target: { value: '   ' } });
    fireEvent.change(screen.getByLabelText(/Описание субъекта/), { target: { value: 'Описание' } });
    fireEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
    expect(screen.getByRole('alert')).toBeInTheDocument();
  };
  submitInvalid();
  rerender(<DetentionRequestEditorModal {...props} open={false} />);
  rerender(<DetentionRequestEditorModal {...props} open />);
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  submitInvalid();
  rerender(<DetentionRequestEditorModal {...props} incidentId={6} open />);
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});

it('prefills editing, requires a changed-duration reason and preserves the draft after failure', async () => {
  (api.updateDetentionRequest as jest.Mock).mockRejectedValue(new Error('Конфликт состояния'));
  render(<DetentionRequestEditorModal token="tok" open incidentId={8} request={mockDetentionRequest()}
    onClose={jest.fn()} onSaved={jest.fn()} />);
  expect(screen.getByLabelText(/Имя или обозначение/)).toHaveValue('Субъект 7');
  fireEvent.change(screen.getByLabelText(/Срок заключения/), { target: { value: '15' } });
  fireEvent.change(screen.getByLabelText(/Причина/), { target: { value: '   ' } });
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  expect(api.updateDetentionRequest).not.toHaveBeenCalled();
  expect(screen.getByRole('alert')).toHaveTextContent('Укажите причину изменения срока');
  fireEvent.change(screen.getByLabelText(/Срок заключения/), { target: { value: '30' } });
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  fireEvent.change(screen.getByLabelText(/Срок заключения/), { target: { value: '15' } });
  expect(screen.getByRole('alert')).toHaveTextContent('Укажите причину изменения срока');
  fireEvent.change(screen.getByLabelText(/Причина/), { target: { value: 'Пересмотр срока' } });
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Конфликт состояния');
  fireEvent.change(screen.getByLabelText(/Имя или обозначение/), { target: { value: 'Рон' } });
  expect(screen.getByRole('alert')).toHaveTextContent('Конфликт состояния');
  expect(screen.getByLabelText(/Срок заключения/)).toHaveValue(15);
});

it('keeps a same-ID draft and ignores the save after unmounting', async () => {
  let resolve!: (value: ReturnType<typeof mockDetentionRequest>) => void;
  (api.updateDetentionRequest as jest.Mock).mockImplementation(() => new Promise((done) => { resolve = done; }));
  const saved = jest.fn(); const close = jest.fn();
  const view = render(<DetentionRequestEditorModal token="tok" open incidentId={8} request={mockDetentionRequest()}
    onClose={close} onSaved={saved} />);
  fireEvent.change(screen.getByLabelText(/Описание субъекта/), { target: { value: 'Мой черновик' } });
  view.rerender(<DetentionRequestEditorModal token="tok" open incidentId={8}
    request={mockDetentionRequest({ subjectDescription: 'Серверное обновление' })} onClose={close} onSaved={saved} />);
  expect(screen.getByLabelText(/Описание субъекта/)).toHaveValue('Мой черновик');
  const saveButton = screen.getByRole('button', { name: 'Сохранить' });
  act(() => {
    saveButton.click();
    expect(saveButton).toBeEnabled();
    saveButton.click();
  });
  expect(api.updateDetentionRequest).toHaveBeenCalledTimes(1);
  await userEvent.keyboard('{Escape}'); expect(close).not.toHaveBeenCalled();
  view.unmount(); await act(async () => resolve(mockDetentionRequest()));
  expect(saved).not.toHaveBeenCalled();
});

it('searches species and can clear the choice', async () => {
  render(<DetentionRequestEditorModal token="tok" open incidentId={8} onClose={jest.fn()} onSaved={jest.fn()} />);
  fireEvent.change(screen.getByLabelText('Поиск вида'), { target: { value: 'сли' } });
  const selectSpecies = await screen.findByRole('button', { name: /Выбрать.*Слизень/ });
  await act(async () => selectSpecies.click());
  expect(screen.getByRole('button', { name: 'Убрать вид' })).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Убрать вид' }));
  expect(screen.queryByRole('button', { name: 'Убрать вид' })).not.toBeInTheDocument();
});

it('omits an unselected species in the full replacement payload', async () => {
  (api.updateDetentionRequest as jest.Mock).mockResolvedValue(mockDetentionRequest());
  const saved = jest.fn();
  render(<DetentionRequestEditorModal token="tok" open incidentId={8} request={mockDetentionRequest({ alienId: 1 })}
    onClose={jest.fn()} onSaved={saved} />);
  expect(await screen.findByText('Слизень')).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Убрать вид' }));
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  await waitFor(() => expect(saved).toHaveBeenCalledTimes(1));
  expect((api.updateDetentionRequest as jest.Mock).mock.calls[0][2]).not.toHaveProperty('alienId');
});
