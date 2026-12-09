import React from 'react';
import { NavLink } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { getNavigationItems } from '../auth/navigation';
import { MIB_LOGO_PATH } from '../constants';
import { NotificationsPanel } from './NotificationsPanel';
import { NotificationToasts } from './NotificationToasts';
import { UserAvatar } from './UserAvatar';
import { NotificationsState } from '../hooks/useNotifications';

function BellIcon() {
  return (
    <svg
      className="icon icon--bell"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9" />
      <path d="M13.73 21a2 2 0 0 1-3.46 0" />
    </svg>
  );
}

interface AppHeaderProps {
  notifications: NotificationsState;
  notificationsOpen: boolean;
  onToggleNotifications: () => void;
  onCloseNotifications: () => void;
  onNavigateToIncident?: (incidentId: number) => void;
  onNavigateToMonitoringAlerts?: () => void;
}

export function AppHeader({
  notifications,
  notificationsOpen,
  onToggleNotifications,
  onCloseNotifications,
  onNavigateToIncident,
  onNavigateToMonitoringAlerts,
}: AppHeaderProps) {
  const { profile, access } = useAuth();
  const { unreadCount } = notifications;
  const login = profile.login;
  const navigation = getNavigationItems(access);
  return (
    <header className="app-header">
      <div className="app-header__brand">
        <img src={MIB_LOGO_PATH} alt="MIB" className="app-header__logo" />
      </div>

      {navigation.length > 0 && (
        <nav className="app-header__nav" aria-label="Разделы">
          {navigation.map(({ to, label }) => <NavLink key={to} to={to}
            className={({ isActive }) => `app-header__tab${isActive ? ' app-header__tab--active' : ''}`}>
            {label}
          </NavLink>)}
        </nav>
      )}

      <div className="app-header__actions">
        <div className="notifications">
          <button
            type="button"
            className="btn btn--ghost app-header__bell"
            onClick={onToggleNotifications}
            aria-label={`Уведомления${unreadCount > 0 ? `, непрочитанных: ${unreadCount}` : ''}`}
            aria-expanded={notificationsOpen}
          >
            <BellIcon />
            {unreadCount > 0 && <span className="app-header__badge">{unreadCount}</span>}
          </button>
          <NotificationsPanel
            notifications={notifications}
            open={notificationsOpen}
            onClose={onCloseNotifications}
            onNavigateToIncident={onNavigateToIncident}
            onNavigateToMonitoringAlerts={onNavigateToMonitoringAlerts}
          />
        </div>
        <NavLink
          to="/profile"
          className={({ isActive }) =>
            isActive ? 'app-header__profile app-header__profile--active' : 'app-header__profile'
          }
        >
          {login && <UserAvatar login={login} size={28} />}
          <span>{login}</span>
        </NavLink>
      </div>
      <NotificationToasts items={notifications.arrivals}
        onRead={notifications.markRead} onDismiss={notifications.dismissArrival}
        onNavigateToIncident={onNavigateToIncident} onNavigateToMonitoringAlerts={onNavigateToMonitoringAlerts} />
    </header>
  );
}
