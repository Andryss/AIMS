import React from 'react';
import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import App from './App';
import * as api from './api/client';
import { TOKEN_STORAGE_KEY, SYSTEM_NAME } from './constants';
import { analyticsPath, analyticsPeriod, mockAnalyticsRequests } from './test/analyticsTestData';
import { mockAlien, mockDetentionRequest, mockEquipment, mockEquipmentMovement, mockIncident, mockIncidentList, mockMonitoringAlert, mockMonitoringAlertList, mockProfile, mockTender } from './test/testData';

jest.mock('./api/client');

const signIn = api.signIn as jest.MockedFunction<typeof api.signIn>;
const getAuthMe = api.getAuthMe as jest.MockedFunction<typeof api.getAuthMe>;
const getUnreadNotificationsCount = api.getUnreadNotificationsCount as jest.MockedFunction<
  typeof api.getUnreadNotificationsCount
>;
const listIncidents = api.listIncidents as jest.MockedFunction<typeof api.listIncidents>;
const listNotifications = api.listNotifications as jest.MockedFunction<typeof api.listNotifications>;

describe('App', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    mockAnalyticsRequests();
    localStorage.clear();
    getUnreadNotificationsCount.mockResolvedValue({ count: 0 });
    listIncidents.mockResolvedValue(mockIncidentList({ items: [] }));
    listNotifications.mockResolvedValue({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    (api.listEquipment as jest.Mock).mockResolvedValue({ items: [mockEquipment()], page: 0, size: 10,
      totalElements: 1, totalPages: 1 });
    (api.batchUsers as jest.Mock).mockResolvedValue({ items: [] });
    (api.listEquipmentMovements as jest.Mock).mockResolvedValue({ items: [mockEquipmentMovement()], page: 0,
      size: 10, totalElements: 1, totalPages: 1 });
    (api.getEquipmentMovement as jest.Mock).mockResolvedValue(mockEquipmentMovement());
    (api.getIncident as jest.Mock).mockResolvedValue(mockIncident());
    (api.listIncidentComments as jest.Mock).mockResolvedValue({ items: [], page: 0, size: 20,
      totalElements: 0, totalPages: 0 });
    (api.listEquipmentMovementHistory as jest.Mock).mockResolvedValue({ items: [], page: 0, size: 10,
      totalElements: 0, totalPages: 0 });
  });

  it('opens Debug for an administrator at its direct URL', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ roles: ['ADMIN'], permissions: [] }));
    render(<MemoryRouter initialEntries={['/debug']}><App /></MemoryRouter>);
    expect(await screen.findByRole('heading', { name: 'Debug' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Debug' })).toHaveAttribute('href', '/debug');
    expect(screen.getByLabelText(/^Ключ доступа/)).toBeInTheDocument();
  });

  it.each(['OPERATOR', 'ANALYST', 'AGENT'])('guards the Debug route for %s', async (role) => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ roles: [role] }));
    render(<MemoryRouter initialEntries={['/debug']}><App /></MemoryRouter>);
    await screen.findByRole('heading', { name: 'Инциденты' });
    expect(screen.queryByRole('link', { name: 'Debug' })).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/^Ключ доступа/)).not.toBeInTheDocument();
  });

  it.each(['/', '/detention-requests/7'])('opens detention pages for the guard from %s', async (path) => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ login: 'prison_guard', roles: ['PRISON_GUARD'],
      permissions: ['DETENTION_READ', 'DETENTION_EDIT', 'DETENTION_PROCESS', 'INCIDENT_READ', 'ALIEN_READ', 'USER_READ'] }));
    (api.listDetentionRequests as jest.Mock).mockResolvedValue({ items: [mockDetentionRequest()], page: 0, size: 10,
      totalPages: 1, totalElements: 1 });
    (api.getDetentionRequest as jest.Mock).mockResolvedValue(mockDetentionRequest());
    (api.listDetentionRequestHistory as jest.Mock).mockResolvedValue({ items: [], page: 0, size: 10, totalPages: 0, totalElements: 0 });
    render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
    await screen.findByRole('heading', { name: path === '/' ? 'Заявки на заключение' : 'Заявка на заключение #7' });
    expect(screen.getByRole('link', { name: 'Заключение' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Инциденты' })).toBeInTheDocument();
  });

  it.each(['/detention-requests', '/detention-requests/7'])('guards detention routes %s without read permission', async (path) => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile());
    render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
    await screen.findByRole('link', { name: 'Инциденты' });
    expect(screen.queryByRole('link', { name: 'Заключение' })).not.toBeInTheDocument();
    expect(api.getDetentionRequest).not.toHaveBeenCalled();
    expect(api.listDetentionRequests).not.toHaveBeenCalled();
  });

  it('starts management on analytics and keeps incident cards available', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ login: 'management', roles: ['MANAGEMENT'],
      permissions: ['ANALYTICS_READ', 'INCIDENT_READ'] }));
    render(<MemoryRouter><App /></MemoryRouter>);
    expect(await screen.findByRole('heading', { name: 'Аналитика' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Инциденты' })).toBeInTheDocument();
    await waitFor(() => expect(screen.queryAllByText(/^Загрузка:/)).toHaveLength(0));
  });

  it('preserves a direct analytics URL while loading the profile', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ roles: ['ADMIN'], permissions: ['ANALYTICS_READ'] }));
    render(<MemoryRouter initialEntries={[analyticsPath('detentions')]}><App /></MemoryRouter>);
    expect(await screen.findByRole('heading', { name: 'Аналитика' })).toBeInTheDocument();
    await waitFor(() => expect(api.getDetentionCreatedCount).toHaveBeenCalledWith('saved-token', analyticsPeriod));
    expect(api.getIncidentCreatedCount).not.toHaveBeenCalled();
    await waitFor(() => expect(screen.queryAllByText(/^Загрузка:/)).toHaveLength(0));
  });

  it('does not expose analytics or fetch statistics without its permission', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile());
    render(<MemoryRouter initialEntries={['/analytics']}><App /></MemoryRouter>);
    expect(await screen.findByRole('heading', { name: 'Инциденты' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Аналитика' })).not.toBeInTheDocument();
    expect(api.getIncidentCreatedCount).not.toHaveBeenCalled();
  });

  it('lands the tender manager on tenders and restores a direct tender route', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ login: 'tender_manager', roles: ['TENDER_MANAGER'],
      permissions: ['TENDER_READ', 'TENDER_CREATE', 'TENDER_MANAGE', 'EQUIPMENT_READ', 'INCIDENT_READ'] }));
    (api.listTenders as jest.Mock).mockResolvedValue({ items: [mockTender()], page: 0, size: 10,
      totalElements: 1, totalPages: 1 });
    render(<MemoryRouter><App /></MemoryRouter>);
    expect(await screen.findByRole('heading', { name: 'Тендеры' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Тендеры' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Создать тендер' })).toBeInTheDocument();
  });

  it.each(['/tenders', '/tenders/4'])('guards the tender route %s without read permission', async (path) => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile());
    render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
    await screen.findByRole('link', { name: 'Инциденты' });
    expect(screen.queryByRole('link', { name: 'Тендеры' })).not.toBeInTheDocument();
    expect(api.getTender).not.toHaveBeenCalled();
    expect(api.listTenders).not.toHaveBeenCalled();
  });

  it('preserves the direct tender route until the profile is loaded', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ roles: ['STOREKEEPER'],
      permissions: ['TENDER_READ', 'EQUIPMENT_READ'] }));
    (api.getTender as jest.Mock).mockResolvedValue(mockTender());
    (api.listTenderParticipants as jest.Mock).mockResolvedValue({ items: [], page: 0, size: 10,
      totalElements: 0, totalPages: 0 });
    (api.listTenderHistory as jest.Mock).mockResolvedValue({ items: [], page: 0, size: 10,
      totalElements: 0, totalPages: 0 });
    render(<MemoryRouter initialEntries={['/tenders/4']}><App /></MemoryRouter>);
    expect(await screen.findByRole('heading', { name: 'Тендер #4' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Редактировать тендер' })).not.toBeInTheDocument();
  });

  it('does not link an incident from a tender when incident read permission is absent', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ roles: ['STOREKEEPER'], permissions: ['TENDER_READ'] }));
    (api.getTender as jest.Mock).mockResolvedValue(mockTender({ incidentId: 8 }));
    (api.listTenderParticipants as jest.Mock).mockResolvedValue({ items: [], page: 0, size: 10,
      totalElements: 0, totalPages: 0 });
    (api.listTenderHistory as jest.Mock).mockResolvedValue({ items: [], page: 0, size: 10,
      totalElements: 0, totalPages: 0 });
    render(<MemoryRouter initialEntries={['/tenders/4']}><App /></MemoryRouter>);
    expect(await screen.findByText('Инцидент #8')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Инцидент #8' })).not.toBeInTheDocument();
  });

  it('lands the storekeeper on the warehouse and retains incident navigation', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ login: 'storekeeper', roles: ['STOREKEEPER'],
      permissions: ['INCIDENT_READ', 'EQUIPMENT_READ', 'EQUIPMENT_WRITE'] }));
    render(<MemoryRouter><App /></MemoryRouter>);
    expect(await screen.findByRole('heading', { name: 'Склад' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Инциденты' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Добавить оборудование' })).toBeInTheDocument();
  });

  it('restores a direct movement route after loading the profile', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ roles: ['AGENT'], permissions: [
      'INCIDENT_READ', 'EQUIPMENT_READ', 'EQUIPMENT_MOVEMENT_READ',
    ] }));
    render(<MemoryRouter initialEntries={['/equipment-movements/7']}><App /></MemoryRouter>);
    expect(await screen.findByRole('heading', { name: 'Заявка #7 — Выдача' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Движение оборудования' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Редактировать заявку' })).not.toBeInTheDocument();
  });

  it.each([
    ['AGENT', ['INCIDENT_READ', 'EQUIPMENT_READ'], true],
    ['CLEANER', ['INCIDENT_READ'], false],
  ])('guards warehouse navigation for %s', async (role, permissions, visible) => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ roles: [role as string], permissions: permissions as string[] }));
    render(<MemoryRouter><App /></MemoryRouter>);
    await screen.findByRole('link', { name: 'Инциденты' });
    expect(Boolean(screen.queryByRole('link', { name: 'Склад' }))).toBe(visible);
  });

  it('renders sign in form with system name and fields', () => {
    render(
      <MemoryRouter>
        <App />
      </MemoryRouter>,
    );
    expect(screen.getByRole('heading', { name: SYSTEM_NAME })).toBeInTheDocument();
    expect(screen.getByLabelText(/Логин/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Пароль/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Войти/i })).toBeInTheDocument();
  });

  it('signs in and shows incidents tab for operator', async () => {
    signIn.mockResolvedValue({ accessToken: 'jwt-token' });
    getAuthMe.mockResolvedValue(mockProfile());

    render(
      <MemoryRouter>
        <App />
      </MemoryRouter>,
    );

    await userEvent.type(screen.getByLabelText(/Логин/i), 'operator');
    await userEvent.type(screen.getByLabelText(/Пароль/i), 'operator');
    await userEvent.click(screen.getByRole('button', { name: /Войти/i }));

    await waitFor(() => {
      expect(localStorage.getItem(TOKEN_STORAGE_KEY)).toBe('jwt-token');
    });
    await waitFor(() => {
      expect(screen.getByRole('link', { name: 'Инциденты' })).toBeInTheDocument();
    });
    await userEvent.click(screen.getByRole('link', { name: 'Инциденты' }));
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Инциденты' })).toBeInTheDocument();
    });
    expect(listIncidents).toHaveBeenCalled();
  });

  it('restores session from localStorage', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ login: 'analyst', roles: ['ANALYST'] }));

    render(
      <MemoryRouter>
        <App />
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(getAuthMe).toHaveBeenCalledWith('saved-token');
    });
    await waitFor(() => {
      expect(screen.getByRole('link', { name: 'Инциденты' })).toBeInTheDocument();
    });
    await userEvent.click(screen.getByRole('link', { name: 'Инциденты' }));
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Инциденты' })).toBeInTheDocument();
    });
  });

  it('shows sign-in error on failed login', async () => {
    signIn.mockRejectedValueOnce(new Error('Неверный пароль'));

    render(
      <MemoryRouter>
        <App />
      </MemoryRouter>,
    );

    await userEvent.type(screen.getByLabelText(/Логин/i), 'operator');
    await userEvent.type(screen.getByLabelText(/Пароль/i), 'wrong');
    await userEvent.click(screen.getByRole('button', { name: /Войти/i }));

    await waitFor(() => {
      expect(screen.getByText('Неверный пароль')).toBeInTheDocument();
    });
  });

  it('opens notifications panel when bell is clicked', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile());
    getUnreadNotificationsCount.mockResolvedValue({ count: 2 });

    render(
      <MemoryRouter>
        <App />
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Уведомления/ })).toBeInTheDocument();
    });

    await userEvent.click(screen.getByRole('button', { name: /Уведомления/ }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Уведомления' })).toBeInTheDocument();
    });
    expect(listNotifications).toHaveBeenCalled();
  });

  describe('live notifications', () => {
    beforeEach(() => {
      jest.useFakeTimers();
      localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
      getAuthMe.mockResolvedValue(mockProfile());
      (api.markNotificationRead as jest.Mock).mockResolvedValue(undefined);
    });
    afterEach(() => { jest.useRealTimers(); });

    const entityCards = [
      { type: 'EQUIPMENT', permission: 'EQUIPMENT_READ', label: 'Оборудование №7',
        path: '/equipment/7', heading: 'Оборудование из уведомления', getCard: api.getEquipment,
        data: () => mockEquipment({ id: 7, model: 'Оборудование из уведомления' }) },
      { type: 'EQUIPMENT_MOVEMENT', permission: 'EQUIPMENT_MOVEMENT_READ', label: 'Заявка на оборудование №7',
        path: '/equipment-movements/7', heading: /^Заявка #7/, getCard: api.getEquipmentMovement,
        data: () => mockEquipmentMovement({ id: 7 }) },
      { type: 'TENDER', permission: 'TENDER_READ', label: 'Тендер №7',
        path: '/tenders/7', heading: 'Тендер #7', getCard: api.getTender,
        data: () => mockTender({ id: 7 }) },
      { type: 'DETENTION_REQUEST', permission: 'DETENTION_READ', label: 'Заявка на заключение №7',
        path: '/detention-requests/7', heading: 'Заявка на заключение #7', getCard: api.getDetentionRequest,
        data: () => mockDetentionRequest({ id: 7 }) },
    ];

    function prepareEntityCard(entry: typeof entityCards[number]) {
      (entry.getCard as jest.Mock).mockResolvedValue(entry.data());
      const page = { items: [], page: 0, size: 10, totalElements: 0, totalPages: 0 };
      (api.listEquipmentHistory as jest.Mock).mockResolvedValue(page);
      (api.listTenderHistory as jest.Mock).mockResolvedValue(page);
      (api.listTenderParticipants as jest.Mock).mockResolvedValue(page);
      (api.listDetentionRequestHistory as jest.Mock).mockResolvedValue(page);
      (api.getAlien as jest.Mock).mockResolvedValue(mockAlien());
    }

    it.each(entityCards.flatMap((entry) => ['panel', 'toast'].map((source) => ({ ...entry, source }))))
    ('opens the $type card from a notification in the $source', async (entry) => {
      prepareEntityCard(entry);
      getAuthMe.mockResolvedValue(mockProfile({ roles: ['ADMIN'], permissions: [entry.permission] }));
      const notificationPage = { items: [{ id: 41, message: 'Новая связанная сущность', read: false,
        relatedEntities: [`${entry.type}:7`, `${entry.type}:7`], createdAt: '2026-12-23T12:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 };
      if (entry.source === 'panel') {
        listNotifications.mockResolvedValue(notificationPage);
      }
      const view = render(<MemoryRouter initialEntries={['/profile']}><App /></MemoryRouter>);
      await act(async () => { jest.advanceTimersByTime(0); });
      if (entry.source === 'toast') {
        listNotifications.mockResolvedValue(notificationPage);
        getUnreadNotificationsCount.mockResolvedValue({ count: 1 });
        await act(async () => { jest.advanceTimersByTime(5000); });
      } else {
        await userEvent.click(screen.getByRole('button', { name: /^Уведомления/ }));
      }
      const region = screen.getByRole('region', { name: entry.source === 'panel' ? 'Уведомления' : 'Новые уведомления' });
      expect(within(region).getAllByRole('button', { name: entry.label })).toHaveLength(1);
      getUnreadNotificationsCount.mockResolvedValue({ count: 0 });
      await userEvent.click(within(region).getByRole('button', { name: entry.label }));
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.getByRole('heading', { name: entry.heading })).toBeInTheDocument();
      expect(entry.getCard).toHaveBeenCalledWith('saved-token', 7);
      expect(api.markNotificationRead).toHaveBeenCalledTimes(1);
      expect(api.markNotificationRead).toHaveBeenCalledWith('saved-token', 41);
      expect(screen.queryByRole('region', { name: 'Уведомления' })).not.toBeInTheDocument();
      expect(screen.getByRole('region', { name: 'Новые уведомления' })).toBeEmptyDOMElement();
      view.unmount();
    });

    it.each(entityCards)('hides the $type card action without its read permission', async (entry) => {
      getAuthMe.mockResolvedValue(mockProfile({ roles: ['ADMIN'], permissions: [] }));
      listNotifications.mockResolvedValue({ items: [{ id: 42, message: 'Уведомление без доступа к карточке',
        read: false, relatedEntities: [`${entry.type}:7`], createdAt: '2026-12-23T12:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 });
      const view = render(<MemoryRouter initialEntries={['/profile']}><App /></MemoryRouter>);
      await act(async () => { jest.advanceTimersByTime(0); });
      await userEvent.click(screen.getByRole('button', { name: /^Уведомления/ }));
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.getByText('Уведомление без доступа к карточке')).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: entry.label })).not.toBeInTheDocument();
      expect(entry.getCard).not.toHaveBeenCalled();
      view.unmount();
    });

    it.each(entityCards)('refreshes the $type card when a notification opens its current URL', async (entry) => {
      prepareEntityCard(entry);
      getAuthMe.mockResolvedValue(mockProfile({ roles: ['ADMIN'], permissions: [entry.permission] }));
      const view = render(<MemoryRouter initialEntries={[entry.path]}><App /></MemoryRouter>);
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.getByRole('heading', { name: entry.heading })).toBeInTheDocument();
      expect(entry.getCard).toHaveBeenCalledTimes(1);
      listNotifications.mockResolvedValue({ items: [{ id: 43, message: 'Обновление открытой карточки',
        read: false, relatedEntities: [`${entry.type}:7`], createdAt: '2026-12-23T12:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 });
      await act(async () => { jest.advanceTimersByTime(5000); });
      await userEvent.click(within(screen.getByRole('region', { name: 'Новые уведомления' }))
        .getByRole('button', { name: entry.label }));
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(entry.getCard).toHaveBeenCalledTimes(2);
      expect(entry.getCard).toHaveBeenLastCalledWith('saved-token', 7);
      expect(screen.getByRole('heading', { name: entry.heading })).toBeInTheDocument();
      view.unmount();
    });

    it.each(['panel', 'toast'])('opens monitoring alerts and reads a notification from the %s', async (source) => {
      getAuthMe.mockResolvedValue(mockProfile({ roles: ['OPERATOR'], permissions: ['MONITORING_ALERT_READ'] }));
      (api.listMonitoringAlerts as jest.Mock).mockResolvedValue({ items: [], page: 0, size: 12,
        totalElements: 0, totalPages: 0 });
      const notificationPage = { items: [{ id: 14, message: 'Получен внешний алерт', read: false,
        relatedEntities: ['MONITORING_ALERT:42'], createdAt: '2026-12-08T10:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 };
      if (source === 'panel') { listNotifications.mockResolvedValue(notificationPage); }
      const view = render(<MemoryRouter initialEntries={['/profile']}><App /></MemoryRouter>);
      await act(async () => { jest.advanceTimersByTime(0); });
      if (source === 'toast') {
        listNotifications.mockResolvedValue(notificationPage);
        getUnreadNotificationsCount.mockResolvedValue({ count: 1 });
        await act(async () => { jest.advanceTimersByTime(5000); });
      } else {
        await userEvent.click(screen.getByRole('button', { name: /^Уведомления/ }));
        await act(async () => { jest.advanceTimersByTime(0); });
      }
      const region = screen.getByRole('region', { name: source === 'panel' ? 'Уведомления' : 'Новые уведомления' });
      getUnreadNotificationsCount.mockResolvedValue({ count: 0 });
      await userEvent.click(within(region).getByRole('button', { name: 'Входящие алерты' }));
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.getByRole('heading', { name: 'Входящие алерты' })).toBeInTheDocument();
      expect(api.markNotificationRead).toHaveBeenCalledWith('saved-token', 14);
      expect(screen.queryByRole('region', { name: 'Уведомления' })).not.toBeInTheDocument();
      expect(screen.getByRole('region', { name: 'Новые уведомления' })).toBeEmptyDOMElement();
      view.unmount();
    });

    it.each([
      { roles: ['OPERATOR'], permissions: [] },
      { roles: ['ANALYST'], permissions: ['MONITORING_ALERT_READ'] },
    ])('hides monitoring notification actions when access is not granted: %j', async (profile) => {
      getAuthMe.mockResolvedValue(mockProfile(profile));
      const view = render(<MemoryRouter initialEntries={['/profile']}><App /></MemoryRouter>);
      await act(async () => { jest.advanceTimersByTime(0); });
      listNotifications.mockResolvedValue({ items: [{ id: 15, message: 'Алерт без доступа', read: false,
        relatedEntities: ['MONITORING_ALERT:42'], createdAt: '2026-12-08T10:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 });
      await act(async () => { jest.advanceTimersByTime(5000); });
      expect(screen.getByText('Алерт без доступа')).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Входящие алерты' })).not.toBeInTheDocument();
      expect(api.listMonitoringAlerts).not.toHaveBeenCalled();
      view.unmount();
    });

    it('refreshes monitoring alerts when the notification opens their already active tab', async () => {
      getAuthMe.mockResolvedValue(mockProfile({ roles: ['OPERATOR'], permissions: ['MONITORING_ALERT_READ'] }));
      (api.listMonitoringAlerts as jest.Mock).mockResolvedValue(mockMonitoringAlertList({
        items: [mockMonitoringAlert({ location: 'Алерты до обновления', mediaUrls: [] })],
      }));
      const view = render(<MemoryRouter initialEntries={['/monitoring/alerts']}><App /></MemoryRouter>);
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.getByText('Алерты до обновления')).toBeInTheDocument();
      (api.listMonitoringAlerts as jest.Mock).mockResolvedValue(mockMonitoringAlertList({
        items: [mockMonitoringAlert({ id: 42, location: 'Новый алерт после обновления', mediaUrls: [] })],
      }));
      listNotifications.mockResolvedValue({ items: [{ id: 16, message: 'Новый внешний алерт', read: false,
        relatedEntities: ['MONITORING_ALERT:42'], createdAt: '2026-12-08T10:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 });
      await act(async () => { jest.advanceTimersByTime(5000); });
      await userEvent.click(within(screen.getByRole('region', { name: 'Новые уведомления' }))
        .getByRole('button', { name: 'Входящие алерты' }));
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.getByText('Новый алерт после обновления')).toBeInTheDocument();
      expect(screen.queryByText('Алерты до обновления')).not.toBeInTheDocument();
      view.unmount();
    });

    it('updates the bell and open panel without user refresh and removes a toast when read', async () => {
      const view = render(<MemoryRouter initialEntries={['/profile']}><App /></MemoryRouter>);
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.getByRole('region', { name: 'Новые уведомления' })).toBeEmptyDOMElement();
      await userEvent.click(screen.getByRole('button', { name: 'Уведомления' }));
      await act(async () => { jest.advanceTimersByTime(0); });
      listNotifications.mockResolvedValue({ items: [{ id: 8, message: 'Новый инцидент для проверки', read: false,
        relatedEntities: ['INCIDENT:37'], createdAt: '2026-12-07T12:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 });
      getUnreadNotificationsCount.mockResolvedValue({ count: 1 });
      await act(async () => { jest.advanceTimersByTime(5000); });
      expect(screen.getByRole('button', { name: 'Уведомления, непрочитанных: 1' })).toBeInTheDocument();
      expect(screen.getByRole('region', { name: 'Новые уведомления' })).toHaveTextContent('Новый инцидент для проверки');
      const panel = screen.getByRole('region', { name: 'Уведомления' });
      expect(within(panel).getByText('Новый инцидент для проверки')).toBeInTheDocument();
      getUnreadNotificationsCount.mockResolvedValue({ count: 0 });
      await userEvent.click(within(panel).getByText('Новый инцидент для проверки'));
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.getByRole('region', { name: 'Новые уведомления' })).toBeEmptyDOMElement();
      expect(screen.getByRole('button', { name: 'Уведомления' })).toBeInTheDocument();
      view.unmount();
    });

    it('opens a new notification incident and marks it read from the toast', async () => {
      const view = render(<MemoryRouter initialEntries={['/profile']}><App /></MemoryRouter>);
      await act(async () => { jest.advanceTimersByTime(0); });
      listNotifications.mockResolvedValue({ items: [{ id: 9, message: 'Нужен анализ', read: false,
        relatedEntities: ['INCIDENT:37'], createdAt: '2026-12-07T12:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 });
      getUnreadNotificationsCount.mockResolvedValue({ count: 1 });
      (api.getIncident as jest.Mock).mockResolvedValue(mockIncident({ id: 37, attachmentFileIds: [] }));
      await act(async () => { jest.advanceTimersByTime(5000); });
      await userEvent.click(within(screen.getByRole('region', { name: 'Новые уведомления' }))
        .getByRole('button', { name: 'Инцидент №37' }));
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.getByRole('heading', { name: 'Инцидент #37' })).toBeInTheDocument();
      expect(api.markNotificationRead).toHaveBeenCalledWith('saved-token', 9);
      expect(screen.getByRole('region', { name: 'Новые уведомления' })).toBeEmptyDOMElement();
      view.unmount();
    });

    it('clears notification cards and stops polling on logout', async () => {
      const view = render(<MemoryRouter initialEntries={['/profile']}><App /></MemoryRouter>);
      await act(async () => { jest.advanceTimersByTime(0); });
      listNotifications.mockResolvedValue({ items: [{ id: 10, message: 'Проверка выхода', read: false,
        relatedEntities: [], createdAt: '2026-12-07T12:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 });
      await act(async () => { jest.advanceTimersByTime(5000); });
      expect(screen.getByText('Проверка выхода')).toBeInTheDocument();
      await userEvent.click(screen.getByRole('button', { name: 'Выйти' }));
      const requests = listNotifications.mock.calls.length;
      await act(async () => { jest.advanceTimersByTime(10000); });
      expect(screen.queryByText('Проверка выхода')).not.toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Войти' })).toBeInTheDocument();
      expect(listNotifications).toHaveBeenCalledTimes(requests);
      view.unmount();
    });

    it('reloads incident data when a notification opens the incident already on screen', async () => {
      (api.getIncident as jest.Mock)
        .mockResolvedValueOnce(mockIncident({ id: 37, description: 'До обновления', attachmentFileIds: [] }))
        .mockResolvedValue(mockIncident({ id: 37, description: 'После обновления', attachmentFileIds: [] }));
      const view = render(<MemoryRouter initialEntries={['/incidents/37']}><App /></MemoryRouter>);
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.getByText('До обновления')).toBeInTheDocument();
      listNotifications.mockResolvedValue({ items: [{ id: 12, message: 'Инцидент обновлён', read: false,
        relatedEntities: ['INCIDENT:37'], createdAt: '2026-12-07T12:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 });
      getUnreadNotificationsCount.mockResolvedValue({ count: 1 });
      await act(async () => { jest.advanceTimersByTime(5000); });
      getUnreadNotificationsCount.mockResolvedValue({ count: 0 });
      await userEvent.click(within(screen.getByRole('region', { name: 'Новые уведомления' }))
        .getByRole('button', { name: 'Инцидент №37' }));
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.getByText('После обновления')).toBeInTheDocument();
      expect(screen.queryByText('До обновления')).not.toBeInTheDocument();
      view.unmount();
    });

    it('does not expose notification incident links when a role lacks INCIDENT_READ', async () => {
      getAuthMe.mockResolvedValue(mockProfile({ roles: ['OPERATOR'], permissions: [] }));
      const view = render(<MemoryRouter initialEntries={['/profile']}><App /></MemoryRouter>);
      await act(async () => { jest.advanceTimersByTime(0); });
      listNotifications.mockResolvedValue({ items: [{ id: 11, message: 'Ограниченный доступ', read: false,
        relatedEntities: ['INCIDENT:37'], createdAt: '2026-12-07T12:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 });
      await act(async () => { jest.advanceTimersByTime(5000); });
      expect(screen.getByText('Ограниченный доступ')).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Инцидент №37' })).not.toBeInTheDocument();
      await userEvent.click(screen.getByRole('button', { name: 'Уведомления' }));
      await act(async () => { jest.advanceTimersByTime(0); });
      expect(screen.queryByRole('button', { name: 'Инцидент №37' })).not.toBeInTheDocument();
      expect(api.markNotificationRead).not.toHaveBeenCalled();
      expect(api.getIncident).not.toHaveBeenCalled();
      view.unmount();
    });
  });

  it('clears invalid session when profile load fails', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'bad-token');
    getAuthMe.mockRejectedValueOnce(new Error('Unauthorized'));

    render(
      <MemoryRouter>
        <App />
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Войти/i })).toBeInTheDocument();
    });
    expect(localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull();
  });
  it('restores a direct species-card URL after loading the profile', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ roles: ['ANALYST'], permissions: ['ALIEN_READ'] }));
    (api.getAlien as jest.Mock).mockResolvedValue(mockAlien());
    render(<MemoryRouter initialEntries={['/aliens/1']}><App /></MemoryRouter>);
    expect(await screen.findByRole('heading', { name: 'Слизень' })).toBeInTheDocument();
    expect(api.getAlien).toHaveBeenCalledWith('saved-token', 1);
  });

  it.each([
    ['ANALYST', ['ALIEN_READ', 'ALIEN_WRITE'], true, true],
    ['ADMIN', ['ALIEN_READ', 'ALIEN_WRITE'], true, true],
    ['ANALYST', ['ALIEN_READ'], true, false],
    ['ANALYST', ['ALIEN_WRITE'], false, false],
    ['AGENT', ['ALIEN_READ', 'ALIEN_WRITE'], false, false],
    ['OPERATOR', [], false, false],
  ])('controls knowledge base for %s with %j', async (role, permissions, visible, writable) => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ roles: [role as string], permissions: permissions as string[] }));
    (api.listAliens as jest.Mock).mockResolvedValue({ items: [], page: 0, size: 10,
      totalElements: 0, totalPages: 0 });
    render(<MemoryRouter initialEntries={['/aliens']}><App /></MemoryRouter>);
    await screen.findByRole('link', { name: /analyst|operator/ });
    await screen.findByRole('heading', { name: visible ? 'База знаний' : 'Инциденты' });
    expect(Boolean(screen.queryByRole('link', { name: 'База знаний' }))).toBe(visible);
    expect(Boolean(screen.queryByRole('heading', { name: 'База знаний' }))).toBe(visible);
    expect(Boolean(screen.queryByRole('button', { name: 'Добавить вид' }))).toBe(writable);
    expect(api.listAliens).toHaveBeenCalledTimes(visible ? 1 : 0);
  });

  it.each(['AGENT', 'CLEANER'])('allows %s to read a species card without the knowledge-base tab', async (role) => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'saved-token');
    getAuthMe.mockResolvedValue(mockProfile({ roles: [role], permissions: ['ALIEN_READ'] }));
    (api.getAlien as jest.Mock).mockResolvedValue(mockAlien());
    render(<MemoryRouter initialEntries={['/aliens/1']}><App /></MemoryRouter>);
    expect(await screen.findByRole('heading', { name: 'Слизень' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'База знаний' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Редактировать вид' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: /К инцидентам/ })).toHaveAttribute('href', '/incidents');
  });

});
