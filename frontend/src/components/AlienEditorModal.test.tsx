import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import * as api from '../api/client';
import { mockAlien } from '../test/testData';
import { AlienEditorModal } from './AlienEditorModal';

jest.mock('../api/client');
const createAlien = api.createAlien as jest.MockedFunction<typeof api.createAlien>;
const updateAlien = api.updateAlien as jest.MockedFunction<typeof api.updateAlien>;

beforeEach(() => jest.clearAllMocks());

it.each([
  { mode: 'creation', editing: false },
  { mode: 'editing', editing: true },
])('saves a species during $mode', async ({ editing }) => {
  const alien = mockAlien();
  const saved = mockAlien({ name: 'Новый вид', description: 'Признаки', threatLevel: 6 });
  createAlien.mockResolvedValue(saved);
  updateAlien.mockResolvedValue(saved);
  const onSaved = jest.fn();
  const onClose = jest.fn();
  render(<AlienEditorModal token="tok" open alien={editing ? alien : null}
    onSaved={onSaved} onClose={onClose} />);
  expect(screen.getByLabelText(/Название/)).toHaveValue(editing ? alien.name : '');
  expect(screen.getByLabelText(/Описание/)).toHaveValue(editing ? alien.description : '');
  expect(screen.getByLabelText(/Уровень угрозы/)).toHaveValue(editing ? 3 : null);
  fireEvent.change(screen.getByLabelText(/Название/), { target: { value: '  Новый вид  ' } });
  fireEvent.change(screen.getByLabelText(/Описание/), { target: { value: '  Признаки  ' } });
  fireEvent.change(screen.getByLabelText(/Уровень угрозы/), { target: { value: '6' } });
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  const payload = { name: 'Новый вид', description: 'Признаки', threatLevel: 6 };
  await waitFor(() => expect(onSaved).toHaveBeenCalledWith(saved));
  expect(updateAlien.mock.calls).toEqual(editing ? [['tok', alien.id, payload]] : []);
  expect(createAlien.mock.calls).toEqual(editing ? [] : [['tok', payload]]);
  expect(onClose).toHaveBeenCalledTimes(1);
});

it.each(['0', '11', '1.5'])('rejects invalid threat level %s', async (level) => {
  render(<AlienEditorModal token="tok" open alien={mockAlien()}
    onSaved={jest.fn()} onClose={jest.fn()} />);
  fireEvent.change(screen.getByLabelText(/Уровень угрозы/), { target: { value: level } });
  fireEvent.submit(screen.getByRole('form', { name: 'Редактировать вид' }));
  expect(await screen.findByRole('alert')).toHaveTextContent(/целым числом/);
  fireEvent.change(screen.getByLabelText(/Уровень угрозы/), { target: { value: '5' } });
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  expect(updateAlien).not.toHaveBeenCalled();
});

it('removes the photo error when the invalid file is removed', async () => {
  render(<AlienEditorModal token="tok" open alien={mockAlien()}
    onSaved={jest.fn()} onClose={jest.fn()} />);
  fireEvent.drop(screen.getByRole('button', { name: /Перетащите файлы/ }), {
    dataTransfer: { files: [new File(['data'], 'invalid.txt', { type: 'text/plain' })], clearData: jest.fn() },
  });
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  expect(screen.getByRole('alert')).toHaveTextContent('Выберите PNG или JPEG');
  await userEvent.click(screen.getByRole('button', { name: 'Удалить invalid.txt' }));
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  expect(api.uploadFile).not.toHaveBeenCalled();
});

it('rejects whitespace-only text', () => {
  render(<AlienEditorModal token="tok" open alien={mockAlien()}
    onSaved={jest.fn()} onClose={jest.fn()} />);
  fireEvent.change(screen.getByLabelText(/Название/), { target: { value: '   ' } });
  fireEvent.submit(screen.getByRole('form', { name: 'Редактировать вид' }));
  expect(screen.getByRole('alert')).toHaveTextContent(/название и описание/);
  expect(updateAlien).not.toHaveBeenCalled();
});

it('clears the whitespace error once both fields are valid even with an invalid threat level', async () => {
  render(<AlienEditorModal token="tok" open alien={null} onSaved={jest.fn()} onClose={jest.fn()} />);
  const name = screen.getByLabelText(/Название/);
  const description = screen.getByLabelText(/Описание/);
  const threat = screen.getByLabelText(/Уровень угрозы/);
  const save = screen.getByRole('button', { name: 'Сохранить' });

  fireEvent.change(name, { target: { value: '   ' } });
  fireEvent.change(description, { target: { value: '   ' } });
  fireEvent.change(threat, { target: { value: '5' } });
  await userEvent.click(save);
  expect(screen.getByRole('alert')).toHaveTextContent('Укажите название и описание вида');

  fireEvent.change(name, { target: { value: 'Янтарный прыгун' } });
  expect(screen.getByRole('alert')).toHaveTextContent('Укажите название и описание вида');
  fireEvent.change(description, { target: { value: 'Существо с янтарным панцирем' } });
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();

  fireEvent.change(threat, { target: { value: '0' } });
  await userEvent.click(save);
  expect(threat).toBeInvalid();
  expect(screen.queryByText('Укажите название и описание вида')).not.toBeInTheDocument();
  expect(createAlien).not.toHaveBeenCalled();
});

it('preserves input after failure and permits retry', async () => {
  updateAlien.mockRejectedValueOnce(new Error('Нет соединения')).mockResolvedValue(mockAlien());
  render(<AlienEditorModal token="tok" open alien={mockAlien()}
    onSaved={jest.fn()} onClose={jest.fn()} />);
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Нет соединения');
  expect(screen.getByLabelText(/Название/)).toHaveValue('Слизень');
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  await waitFor(() => expect(updateAlien).toHaveBeenCalledTimes(2));
});

it('resets fields when opening creation after editing', () => {
  const props = { token: 'tok', onSaved: jest.fn(), onClose: jest.fn() };
  const { rerender } = render(<AlienEditorModal {...props} open alien={mockAlien()} />);
  rerender(<AlienEditorModal {...props} open={false} alien={null} />);
  rerender(<AlienEditorModal {...props} open alien={null} />);
  expect(screen.getByLabelText(/Название/)).toHaveValue('');
  expect(screen.getByLabelText(/Описание/)).toHaveValue('');
  expect(screen.getByLabelText(/Уровень угрозы/)).toHaveValue(null);
});

it('closes on Escape and restores the launcher focus', async () => {
  const onClose = jest.fn();
  const props = { token: 'tok', onSaved: jest.fn(), onClose, alien: null };
  const { rerender } = render(<><button>Открыть</button><AlienEditorModal {...props} open={false} /></>);
  screen.getByRole('button', { name: 'Открыть' }).focus();
  rerender(<><button>Открыть</button><AlienEditorModal {...props} open /></>);
  expect(screen.getByRole('button', { name: 'Закрыть' })).toHaveFocus();
  await userEvent.keyboard('{Escape}');
  expect(onClose).toHaveBeenCalledTimes(1);
  rerender(<><button>Открыть</button><AlienEditorModal {...props} open={false} /></>);
  expect(screen.getByRole('button', { name: 'Открыть' })).toHaveFocus();
  expect(createAlien).not.toHaveBeenCalled();
});

it('blocks repeated submission and closing while saving', async () => {
  updateAlien.mockImplementation(() => new Promise(() => {}));
  const onClose = jest.fn();
  render(<AlienEditorModal token="tok" open alien={mockAlien()}
    onSaved={jest.fn()} onClose={onClose} />);
  await userEvent.click(screen.getByRole('button', { name: 'Сохранить' }));
  expect(screen.getByRole('button', { name: /Сохранить/ })).toBeDisabled();
  await userEvent.keyboard('{Escape}');
  expect(updateAlien).toHaveBeenCalledTimes(1);
  expect(onClose).not.toHaveBeenCalled();
});
