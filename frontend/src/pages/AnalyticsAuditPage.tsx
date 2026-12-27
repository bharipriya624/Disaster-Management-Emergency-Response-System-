import { useCallback, useEffect, useState } from 'react';
import {
  Bell,
  Building2,
  CloudLightning,
  ExternalLink,
  FileText,
  MessageCircle,
  Package,
  RefreshCw,
  Truck,
} from 'lucide-react';
import { analyticsApi, auditApi, notificationApi } from '../api/endpoints';
import { ErrorBanner } from '../components/ErrorBanner';
import { StatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { NOTIFICATION_TYPES } from '../types/api';
import type {
  AuditLogResponse,
  NotificationResponse,
  NotificationType,
  OperationalAnalyticsResponse,
} from '../types/api';
import { formatDateTime, formatEnumLabel, isSafeWhatsappUrl } from '../utils/format';

const AUDIT_ENTITY_TYPES = [
  'User',
  'CyclonePrediction',
  'DisasterIncident',
  'DistressRequest',
  'RescueTeam',
  'RescueMission',
  'ReliefResource',
  'ResourceAllocation',
  'Shelter',
  'Evacuee',
] as const;

export function AnalyticsAuditPage() {
  const { hasRole } = useAuth();
  const isAuthority = hasRole('AUTHORITY');

  const [summary, setSummary] = useState<OperationalAnalyticsResponse | null>(null);
  const [notifications, setNotifications] = useState<NotificationResponse[]>([]);
  const [auditLogs, setAuditLogs] = useState<AuditLogResponse[]>([]);

  const [notifTypeFilter, setNotifTypeFilter] = useState<NotificationType | ''>('');
  const [entityTypeFilter, setEntityTypeFilter] = useState('');

  const [loadingSummary, setLoadingSummary] = useState(true);
  const [loadingAuthorityFeeds, setLoadingAuthorityFeeds] = useState(false);
  const [error, setError] = useState<unknown>(null);

  const loadSummary = useCallback(async () => {
    setLoadingSummary(true);
    setError(null);
    try {
      const data = await analyticsApi.getSummary();
      setSummary(data);
    } catch (err) {
      setError(err);
    } finally {
      setLoadingSummary(false);
    }
  }, []);

  const loadAuthorityFeeds = useCallback(async () => {
    if (!isAuthority) {
      setNotifications([]);
      setAuditLogs([]);
      return;
    }
    setLoadingAuthorityFeeds(true);
    try {
      const [notifList, logList] = await Promise.all([
        notificationApi.listAll(notifTypeFilter || undefined),
        auditApi.listLogs(entityTypeFilter || undefined),
      ]);
      setNotifications(notifList);
      setAuditLogs(logList);
    } catch (err) {
      setError(err);
    } finally {
      setLoadingAuthorityFeeds(false);
    }
  }, [isAuthority, notifTypeFilter, entityTypeFilter]);

  useEffect(() => {
    void loadSummary();
  }, [loadSummary]);

  useEffect(() => {
    void loadAuthorityFeeds();
  }, [loadAuthorityFeeds]);

  function handleRefreshAll() {
    void loadSummary();
    if (isAuthority) {
      void loadAuthorityFeeds();
    }
  }

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div>
          <h2 className="page-title">Reports &amp; Audit Log</h2>
          <p className="page-subtitle">
            Operational totals across active incidents, rescue response times, shelter capacity,
            and supply levels{isAuthority ? ', plus notification and audit records.' : '.'}
          </p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={handleRefreshAll}
            disabled={loadingSummary || loadingAuthorityFeeds}
          >
            <RefreshCw
              size={14}
              className={loadingSummary || loadingAuthorityFeeds ? 'spin' : ''}
              aria-hidden="true"
            />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      {error ? <ErrorBanner error={error} onDismiss={() => setError(null)} /> : null}

      {loadingSummary && !summary ? (
        <div className="loading-panel">
          <div className="spinner" aria-hidden="true" />
          <span>Loading operational summary...</span>
        </div>
      ) : summary ? (
        <>
          <div className="stats-grid">
            <div className={`stat-tile ${summary.criticalActiveIncidents > 0 ? 'stat-tile-danger' : 'stat-tile-info'}`}>
              <span className="stat-label">Active incidents</span>
              <span className="stat-value">{summary.activeIncidents}</span>
              <span className="stat-meta">
                {summary.criticalActiveIncidents} critical · {summary.resolvedOrClosedIncidents}{' '}
                resolved ({summary.totalIncidents} total)
              </span>
            </div>

            <div className={`stat-tile ${summary.pendingDistressRequests > 0 ? 'stat-tile-warning' : 'stat-tile-info'}`}>
              <span className="stat-label">Pending SOS calls</span>
              <span className="stat-value">{summary.pendingDistressRequests}</span>
              <span className="stat-meta">
                {summary.immediateFlaggedDistressRequests} flagged immediate
              </span>
            </div>

            <div className="stat-tile stat-tile-info">
              <span className="stat-label">Avg response time</span>
              <span className="stat-value">
                {summary.averageRescueResponseMinutes.toFixed(1)} min
              </span>
              <span className="stat-meta">
                {summary.completedMissions} completed · {summary.availableRescueTeams}/
                {summary.totalRescueTeams} teams ready
              </span>
            </div>

            <div className={`stat-tile ${summary.overallShelterOccupancyPercent >= 85 ? 'stat-tile-warning' : 'stat-tile-info'}`}>
              <span className="stat-label">Shelter occupancy</span>
              <span className="stat-value">
                {summary.overallShelterOccupancyPercent.toFixed(1)}%
              </span>
              <span className="stat-meta">
                {summary.totalShelterOccupancy}/{summary.totalShelterCapacity} beds ·{' '}
                {summary.nearFullSheltersCount} near capacity
              </span>
            </div>

            <div className={`stat-tile ${summary.lowStockResourcesCount > 0 ? 'stat-tile-danger' : 'stat-tile-info'}`}>
              <span className="stat-label">Low-stock supplies</span>
              <span className="stat-value">{summary.lowStockResourcesCount}</span>
              <span className="stat-meta">
                Of {summary.totalResources} items (&lt;20% remaining)
              </span>
            </div>

            <div className="stat-tile stat-tile-info">
              <span className="stat-label">Cyclone advisories</span>
              <span className="stat-value">{summary.activeCycloneForecasts}</span>
              <span className="stat-meta">
                {summary.highRiskForecastsCount} high-risk · {summary.totalForecastsGenerated} total
              </span>
            </div>
          </div>

          <div className="grid-2">
            <section className="card">
              <div className="card-header">
                <h3 className="card-title">
                  <Truck size={16} style={{ verticalAlign: 'text-bottom', marginRight: 6 }} />
                  Incidents &amp; Rescue Operations
                </h3>
              </div>
              <div className="card-body">
                <div className="table-container">
                  <table className="data-table">
                    <tbody>
                      <tr>
                        <td>Total reported incidents</td>
                        <td>
                          <strong>{summary.totalIncidents}</strong>
                        </td>
                      </tr>
                      <tr>
                        <td>Active incidents (including critical)</td>
                        <td>
                          <strong>{summary.activeIncidents}</strong> ({summary.criticalActiveIncidents}{' '}
                          critical)
                        </td>
                      </tr>
                      <tr>
                        <td>Resolved or closed incidents</td>
                        <td>
                          <strong>{summary.resolvedOrClosedIncidents}</strong>
                        </td>
                      </tr>
                      <tr>
                        <td>Pending SOS / immediate flagged</td>
                        <td>
                          <strong>{summary.pendingDistressRequests}</strong> pending /{' '}
                          <strong>{summary.immediateFlaggedDistressRequests}</strong> immediate
                        </td>
                      </tr>
                      <tr>
                        <td>Rescue teams (ready / deployed / total)</td>
                        <td>
                          <strong>{summary.availableRescueTeams}</strong> /{' '}
                          <strong>{summary.deployedRescueTeams}</strong> /{' '}
                          <strong>{summary.totalRescueTeams}</strong>
                        </td>
                      </tr>
                      <tr>
                        <td>Completed missions &amp; avg response</td>
                        <td>
                          <strong>{summary.completedMissions}</strong> missions ·{' '}
                          <strong>{summary.averageRescueResponseMinutes.toFixed(1)} min</strong>
                        </td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </div>
            </section>

            <section className="card">
              <div className="card-header">
                <h3 className="card-title">
                  <Building2 size={16} style={{ verticalAlign: 'text-bottom', marginRight: 6 }} />
                  Shelters, Inventory &amp; Forecasts
                </h3>
              </div>
              <div className="card-body stack-md">
                <div className="progress-wrap">
                  <div className="progress-meta">
                    <strong>Overall shelter bed occupancy</strong>
                    <span>
                      {summary.totalShelterOccupancy} / {summary.totalShelterCapacity} beds (
                      {summary.overallShelterOccupancyPercent.toFixed(1)}%)
                    </span>
                  </div>
                  <div className="progress-track">
                    <div
                      className={`progress-fill ${
                        summary.overallShelterOccupancyPercent >= 85
                          ? 'progress-warning'
                          : 'progress-ok'
                      }`}
                      style={{
                        width: `${Math.max(0, Math.min(100, summary.overallShelterOccupancyPercent))}%`,
                      }}
                    />
                  </div>
                </div>

                <div className="table-container">
                  <table className="data-table">
                    <tbody>
                      <tr>
                        <td>Total shelters / near capacity (&ge;85%)</td>
                        <td>
                          <strong>{summary.totalShelters}</strong> total ·{' '}
                          <strong>{summary.nearFullSheltersCount}</strong> near full
                        </td>
                      </tr>
                      <tr>
                        <td>Registered evacuees / urgent medical</td>
                        <td>
                          <strong>{summary.totalEvacuees}</strong> total ·{' '}
                          <strong>{summary.urgentMedicalEvacuees}</strong> urgent medical
                        </td>
                      </tr>
                      <tr>
                        <td>
                          <Package size={14} style={{ verticalAlign: 'text-bottom', marginRight: 4 }} />
                          Supply items / low stock (&lt;20%)
                        </td>
                        <td>
                          <strong>{summary.totalResources}</strong> tracked ·{' '}
                          <strong>{summary.lowStockResourcesCount}</strong> low stock
                        </td>
                      </tr>
                      <tr>
                        <td>
                          <CloudLightning
                            size={14}
                            style={{ verticalAlign: 'text-bottom', marginRight: 4 }}
                          />
                          Cyclone advisories (active / high-risk / total)
                        </td>
                        <td>
                          <strong>{summary.activeCycloneForecasts}</strong> /{' '}
                          <strong>{summary.highRiskForecastsCount}</strong> /{' '}
                          <strong>{summary.totalForecastsGenerated}</strong>
                        </td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </div>
            </section>
          </div>
        </>
      ) : null}

      {isAuthority && (
        <>
          <section className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">
                  <Bell size={16} style={{ verticalAlign: 'text-bottom', marginRight: 6 }} />
                  Notification Dispatch Log
                </h3>
                <p className="card-subtitle">
                  Alerts sent across email, console, and WhatsApp share links.
                </p>
              </div>
              <div className="filter-bar">
                <div className="form-group">
                  <label className="form-label" htmlFor="notif-type-filter">
                    Alert type
                  </label>
                  <select
                    id="notif-type-filter"
                    className="form-select"
                    value={notifTypeFilter}
                    onChange={(e) => setNotifTypeFilter(e.target.value as NotificationType | '')}
                  >
                    <option value="">All types</option>
                    {NOTIFICATION_TYPES.map((type) => (
                      <option key={type} value={type}>
                        {formatEnumLabel(type)}
                      </option>
                    ))}
                  </select>
                </div>
              </div>
            </div>

            <div className="table-container">
              {notifications.length === 0 ? (
                <div className="empty-state">
                  {loadingAuthorityFeeds
                    ? 'Loading notification history...'
                    : 'No notifications found for this filter.'}
                </div>
              ) : (
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>ID</th>
                      <th>Type</th>
                      <th>Channel</th>
                      <th>Recipient</th>
                      <th>Message</th>
                      <th>WhatsApp</th>
                      <th>Sent</th>
                    </tr>
                  </thead>
                  <tbody>
                    {notifications.map((notif) => (
                      <tr key={notif.id}>
                        <td>#{notif.id}</td>
                        <td>
                          <StatusBadge value={notif.type} size="sm" />
                        </td>
                        <td className="form-hint">{formatEnumLabel(notif.channel)}</td>
                        <td>{notif.targetRole === 'ALL' ? 'Everyone' : formatEnumLabel(notif.targetRole)}</td>
                        <td>
                          <strong>{notif.title}</strong>
                          <div className="form-hint">{notif.message}</div>
                        </td>
                        <td>
                          {isSafeWhatsappUrl(notif.whatsappUrl) ? (
                            <a
                              href={notif.whatsappUrl}
                              target="_blank"
                              rel="noopener noreferrer"
                              className="btn btn-whatsapp btn-sm"
                            >
                              <MessageCircle size={13} aria-hidden="true" />
                              <span>Open</span>
                              <ExternalLink size={12} aria-hidden="true" />
                            </a>
                          ) : (
                            <span className="form-hint">—</span>
                          )}
                        </td>
                        <td>{formatDateTime(notif.createdAt)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          </section>

          <section className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">
                  <FileText size={16} style={{ verticalAlign: 'text-bottom', marginRight: 6 }} />
                  Audit Trail
                </h3>
                <p className="card-subtitle">
                  History of recorded system actions across all modules.
                </p>
              </div>
              <div className="filter-bar">
                <div className="form-group">
                  <label className="form-label" htmlFor="audit-entity-filter">
                    Record type
                  </label>
                  <select
                    id="audit-entity-filter"
                    className="form-select"
                    value={entityTypeFilter}
                    onChange={(e) => setEntityTypeFilter(e.target.value)}
                  >
                    <option value="">All record types</option>
                    {AUDIT_ENTITY_TYPES.map((entity) => (
                      <option key={entity} value={entity}>
                        {entity}
                      </option>
                    ))}
                  </select>
                </div>
              </div>
            </div>

            <div className="table-container">
              {auditLogs.length === 0 ? (
                <div className="empty-state">
                  {loadingAuthorityFeeds
                    ? 'Loading audit log...'
                    : 'No audit entries match the selected record type.'}
                </div>
              ) : (
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>ID</th>
                      <th>User</th>
                      <th>Action</th>
                      <th>Record</th>
                      <th>Details</th>
                      <th>Time</th>
                    </tr>
                  </thead>
                  <tbody>
                    {auditLogs.map((log) => (
                      <tr key={log.id}>
                        <td>#{log.id}</td>
                        <td>
                          <div style={{ fontWeight: 600 }}>{log.actorEmail}</div>
                          <div className="form-hint">{formatEnumLabel(log.actorRole)}</div>
                        </td>
                        <td style={{ fontFamily: 'var(--font-mono)', fontSize: '12px' }}>
                          {log.action}
                        </td>
                        <td>
                          <strong>{log.entityType}</strong>
                          {log.entityId !== null ? ` #${log.entityId}` : ''}
                        </td>
                        <td>{log.details}</td>
                        <td>{formatDateTime(log.createdAt)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          </section>
        </>
      )}
    </div>
  );
}

export default AnalyticsAuditPage;
