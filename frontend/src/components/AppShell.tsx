import { useCallback, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import {
  AlertOctagon,
  BarChart3,
  Bell,
  Building2,
  CloudLightning,
  ExternalLink,
  LayoutDashboard,
  LogOut,
  Menu,
  MessageCircle,
  Package,
  RefreshCw,
  Shield,
  Truck,
  UserPlus,
  X,
} from 'lucide-react';
import { notificationApi } from '../api/endpoints';
import { useAuth } from '../context/AuthContext';
import type { NotificationResponse, Role } from '../types/api';
import { formatEnumLabel, formatTimeOnly, getInitials, isSafeWhatsappUrl } from '../utils/format';
import { StatusBadge } from './StatusBadge';

export interface NavItemConfig {
  to: string;
  label: string;
  group: 'overview' | 'operations' | 'admin';
  roles: readonly Role[];
  icon: ReactNode;
}

const NAV_ITEMS: readonly NavItemConfig[] = [
  {
    to: '/dashboard',
    label: 'Overview',
    group: 'overview',
    roles: ['AUTHORITY', 'RESCUE_LEAD', 'RESOURCE_MANAGER', 'COORDINATOR', 'CITIZEN'],
    icon: <LayoutDashboard size={16} aria-hidden="true" />,
  },
  {
    to: '/cyclone',
    label: 'Cyclone Forecasts',
    group: 'operations',
    roles: ['AUTHORITY', 'RESCUE_LEAD', 'RESOURCE_MANAGER', 'COORDINATOR', 'CITIZEN'],
    icon: <CloudLightning size={16} aria-hidden="true" />,
  },
  {
    to: '/disasters',
    label: 'Incidents & SOS',
    group: 'operations',
    roles: ['AUTHORITY', 'RESCUE_LEAD', 'RESOURCE_MANAGER', 'COORDINATOR', 'CITIZEN'],
    icon: <AlertOctagon size={16} aria-hidden="true" />,
  },
  {
    to: '/rescue',
    label: 'Rescue Dispatch',
    group: 'operations',
    roles: ['AUTHORITY', 'RESCUE_LEAD', 'COORDINATOR'],
    icon: <Truck size={16} aria-hidden="true" />,
  },
  {
    to: '/resources',
    label: 'Relief Supplies',
    group: 'operations',
    roles: ['RESOURCE_MANAGER', 'AUTHORITY', 'COORDINATOR', 'RESCUE_LEAD'],
    icon: <Package size={16} aria-hidden="true" />,
  },
  {
    to: '/shelters',
    label: 'Shelters & Evacuees',
    group: 'operations',
    roles: ['AUTHORITY', 'RESCUE_LEAD', 'RESOURCE_MANAGER', 'COORDINATOR', 'CITIZEN'],
    icon: <Building2 size={16} aria-hidden="true" />,
  },
  {
    to: '/analytics',
    label: 'Reports & Audit',
    group: 'admin',
    roles: ['AUTHORITY', 'RESCUE_LEAD', 'RESOURCE_MANAGER', 'COORDINATOR'],
    icon: <BarChart3 size={16} aria-hidden="true" />,
  },
  {
    to: '/users',
    label: 'Staff Accounts',
    group: 'admin',
    roles: ['AUTHORITY'],
    icon: <UserPlus size={16} aria-hidden="true" />,
  },
];

export interface AppShellProps {
  children?: ReactNode;
  pageTitle?: string;
  pageSubtitle?: string;
}

export function AppShell({ children, pageTitle, pageSubtitle }: AppShellProps) {
  const { user, logout, hasRole } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [alertsDrawerOpen, setAlertsDrawerOpen] = useState(false);
  const [notifications, setNotifications] = useState<NotificationResponse[]>([]);
  const [loadingAlerts, setLoadingAlerts] = useState(false);

  const visibleNavItems = useMemo(() => {
    if (!user) {
      return [];
    }
    return NAV_ITEMS.filter((item) => hasRole(...item.roles));
  }, [user, hasRole]);

  const navGroups = useMemo(() => {
    const overview = visibleNavItems.filter((item) => item.group === 'overview');
    const operations = visibleNavItems.filter((item) => item.group === 'operations');
    const admin = visibleNavItems.filter((item) => item.group === 'admin');
    return { overview, operations, admin };
  }, [visibleNavItems]);

  const activeNavTitle = useMemo(() => {
    if (pageTitle) {
      return pageTitle;
    }
    const matched = NAV_ITEMS.find((item) => location.pathname.startsWith(item.to));
    return matched?.label ?? 'Coastal Relief';
  }, [location.pathname, pageTitle]);

  const loadRoleAlerts = useCallback(async () => {
    if (!user) {
      return;
    }
    setLoadingAlerts(true);
    try {
      const items = await notificationApi.listMyRole();
      setNotifications(items);
    } catch {
      // Keep previously loaded alerts if background check fails
    } finally {
      setLoadingAlerts(false);
    }
  }, [user]);

  useEffect(() => {
    void loadRoleAlerts();
  }, [loadRoleAlerts, location.pathname]);

  useEffect(() => {
    setMobileMenuOpen(false);
    setAlertsDrawerOpen(false);
  }, [location.pathname]);

  const recentAlerts = useMemo(() => notifications.slice(0, 8), [notifications]);

  function handleLogout() {
    logout();
    navigate('/login', { replace: true });
  }

  return (
    <div className="app-shell">
      {mobileMenuOpen && (
        <div
          className="sidebar-backdrop"
          onClick={() => setMobileMenuOpen(false)}
          aria-hidden="true"
        />
      )}

      <aside className={`sidebar ${mobileMenuOpen ? 'sidebar-open' : ''}`} aria-label="Primary Navigation">
        <div className="sidebar-brand">
          <div className="brand-mark">
            <Shield size={17} aria-hidden="true" />
          </div>
          <div className="sidebar-brand-text">
            <span className="sidebar-brand-title">Coastal Relief</span>
            <span className="sidebar-brand-sub">Operations &amp; Dispatch</span>
          </div>
          <button
            type="button"
            className="sidebar-close-btn"
            onClick={() => setMobileMenuOpen(false)}
            aria-label="Close navigation menu"
          >
            <X size={18} aria-hidden="true" />
          </button>
        </div>

        <nav className="sidebar-nav">
          {navGroups.overview.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              className={({ isActive }) =>
                `sidebar-link ${isActive ? 'sidebar-link-active' : ''}`
              }
            >
              {item.icon}
              <span>{item.label}</span>
            </NavLink>
          ))}

          {navGroups.operations.length > 0 && (
            <>
              <div className="sidebar-section-label">Field Operations</div>
              {navGroups.operations.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  className={({ isActive }) =>
                    `sidebar-link ${isActive ? 'sidebar-link-active' : ''}`
                  }
                >
                  {item.icon}
                  <span>{item.label}</span>
                </NavLink>
              ))}
            </>
          )}

          {navGroups.admin.length > 0 && (
            <>
              <div className="sidebar-section-label">Governance</div>
              {navGroups.admin.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  className={({ isActive }) =>
                    `sidebar-link ${isActive ? 'sidebar-link-active' : ''}`
                  }
                >
                  {item.icon}
                  <span>{item.label}</span>
                </NavLink>
              ))}
            </>
          )}
        </nav>

        {user && (
          <div className="sidebar-user-card">
            <div className="sidebar-user-row">
              <div className="sidebar-avatar" aria-hidden="true">
                {getInitials(user.name)}
              </div>
              <div className="sidebar-user-meta">
                <div className="sidebar-user-name">{user.name}</div>
                <div className="sidebar-user-role">{formatEnumLabel(user.role)}</div>
              </div>
            </div>
            <button
              type="button"
              className="btn btn-sm sidebar-logout-btn"
              onClick={handleLogout}
            >
              <LogOut size={14} aria-hidden="true" />
              <span>Sign out</span>
            </button>
          </div>
        )}
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div className="topbar-left">
            <button
              type="button"
              className="mobile-menu-btn"
              onClick={() => setMobileMenuOpen(true)}
              aria-label="Open navigation menu"
            >
              <Menu size={19} aria-hidden="true" />
            </button>
            <div className="topbar-heading">
              <h1 className="topbar-title">{activeNavTitle}</h1>
              {pageSubtitle && <p className="topbar-subtitle">{pageSubtitle}</p>}
            </div>
          </div>

          <div className="topbar-right">
            {user && (
              <span className="topbar-user-context" title={user.email}>
                Signed in as <strong>{formatEnumLabel(user.role)}</strong>
              </span>
            )}

            <div className="topbar-alerts-anchor">
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setAlertsDrawerOpen((prev) => !prev)}
                aria-expanded={alertsDrawerOpen}
                aria-label="Toggle alerts panel"
              >
                <Bell size={15} aria-hidden="true" />
                <span className="hide-xs">Alerts</span>
                {notifications.length > 0 && (
                  <span className="topbar-alert-count">{notifications.length}</span>
                )}
              </button>

              {alertsDrawerOpen && (
                <div className="alerts-popover" role="dialog" aria-label="Notifications">
                  <div className="alerts-popover-header">
                    <div>
                      <strong>Recent alerts</strong>
                      <span className="alerts-popover-sub">
                        {user ? formatEnumLabel(user.role) : 'All'} &amp; general notices
                      </span>
                    </div>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => void loadRoleAlerts()}
                      disabled={loadingAlerts}
                      aria-label="Refresh alerts"
                    >
                      <RefreshCw size={13} className={loadingAlerts ? 'spin' : ''} />
                    </button>
                  </div>

                  {recentAlerts.length === 0 ? (
                    <div className="alerts-popover-empty">
                      No active alerts right now.
                    </div>
                  ) : (
                    <div className="alerts-popover-list">
                      {recentAlerts.map((item) => (
                        <div key={item.id} className="alerts-popover-item">
                          <div className="alerts-popover-item-top">
                            <StatusBadge value={item.type} size="sm" />
                            <span className="alerts-popover-time">
                              {formatTimeOnly(item.createdAt)}
                            </span>
                          </div>
                          <div className="alerts-popover-title">{item.title}</div>
                          <p className="alerts-popover-msg">{item.message}</p>
                          {isSafeWhatsappUrl(item.whatsappUrl) && (
                            <a
                              href={item.whatsappUrl}
                              target="_blank"
                              rel="noopener noreferrer"
                              className="btn btn-whatsapp btn-sm"
                            >
                              <MessageCircle size={13} aria-hidden="true" />
                              <span>Open in WhatsApp</span>
                              <ExternalLink size={12} aria-hidden="true" />
                            </a>
                          )}
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}
            </div>
          </div>
        </header>

        <main className="page-content">{children ?? <Outlet />}</main>
      </div>
    </div>
  );
}
