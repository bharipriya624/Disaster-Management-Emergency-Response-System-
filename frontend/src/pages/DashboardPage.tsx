import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Bell,
  CloudLightning,
  ExternalLink,
  MessageCircle,
  PhoneCall,
  RefreshCw,
} from 'lucide-react';
import {
  analyticsApi,
  cycloneApi,
  disasterApi,
  distressApi,
  notificationApi,
  shelterApi,
} from '../api/endpoints';
import { ErrorBanner } from '../components/ErrorBanner';
import { StatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import type {
  CyclonePredictionResponse,
  DisasterResponse,
  DistressResponse,
  NotificationResponse,
  OperationalAnalyticsResponse,
  Role,
  ShelterResponse,
} from '../types/api';
import { formatDateTime, formatEnumLabel, isSafeWhatsappUrl } from '../utils/format';

const STAFF_ROLES: readonly Role[] = [
  'AUTHORITY',
  'RESCUE_LEAD',
  'RESOURCE_MANAGER',
  'COORDINATOR',
];

const DISTRESS_QUEUE_ROLES: readonly Role[] = ['AUTHORITY', 'RESCUE_LEAD', 'COORDINATOR'];

export function DashboardPage() {
  const { user, hasRole } = useAuth();

  const isStaff = hasRole(...STAFF_ROLES);
  const canViewDistressQueue = hasRole(...DISTRESS_QUEUE_ROLES);
  const isCitizen = user?.role === 'CITIZEN';

  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState<unknown>(null);

  const [summary, setSummary] = useState<OperationalAnalyticsResponse | null>(null);
  const [activeForecasts, setActiveForecasts] = useState<CyclonePredictionResponse[]>([]);
  const [notifications, setNotifications] = useState<NotificationResponse[]>([]);
  const [pendingDistress, setPendingDistress] = useState<DistressResponse[]>([]);

  const [activeDisasters, setActiveDisasters] = useState<DisasterResponse[]>([]);
  const [shelters, setShelters] = useState<ShelterResponse[]>([]);
  const [myDistress, setMyDistress] = useState<DistressResponse[]>([]);

  const loadDashboard = useCallback(
    async (isBackgroundRefresh = false) => {
      if (!user) {
        return;
      }
      if (isBackgroundRefresh) {
        setRefreshing(true);
      } else {
        setLoading(true);
      }
      setError(null);

      try {
        let firstError: unknown = null;
        if (isStaff) {
          const [summaryRes, forecastRes, notifRes, distressRes] = await Promise.allSettled([
            analyticsApi.getSummary(),
            cycloneApi.getActive(),
            notificationApi.listMyRole(),
            canViewDistressQueue ? distressApi.listPending() : Promise.resolve([]),
          ]);
          if (summaryRes.status === 'fulfilled') setSummary(summaryRes.value);
          else firstError ??= summaryRes.reason;

          if (forecastRes.status === 'fulfilled') setActiveForecasts(forecastRes.value);
          else firstError ??= forecastRes.reason;

          if (notifRes.status === 'fulfilled') setNotifications(notifRes.value);
          else firstError ??= notifRes.reason;

          if (distressRes.status === 'fulfilled') setPendingDistress(distressRes.value);
          else firstError ??= distressRes.reason;

          setActiveDisasters([]);
          setShelters([]);
          setMyDistress([]);
        } else {
          const [forecastRes, disasterRes, shelterRes, myDistressRes, notifRes] =
            await Promise.allSettled([
              cycloneApi.getActive(),
              disasterApi.list({ status: 'ACTIVE' }),
              shelterApi.list(),
              distressApi.listMy(),
              notificationApi.listMyRole(),
            ]);
          setSummary(null);
          setPendingDistress([]);

          if (forecastRes.status === 'fulfilled') setActiveForecasts(forecastRes.value);
          else firstError ??= forecastRes.reason;

          if (disasterRes.status === 'fulfilled') setActiveDisasters(disasterRes.value);
          else firstError ??= disasterRes.reason;

          if (shelterRes.status === 'fulfilled') setShelters(shelterRes.value);
          else firstError ??= shelterRes.reason;

          if (myDistressRes.status === 'fulfilled') setMyDistress(myDistressRes.value);
          else firstError ??= myDistressRes.reason;

          if (notifRes.status === 'fulfilled') setNotifications(notifRes.value);
          else firstError ??= notifRes.reason;
        }
        if (firstError) {
          setError(firstError);
        }
      } catch (err) {
        setError(err);
      } finally {
        setLoading(false);
        setRefreshing(false);
      }
    },
    [user, isStaff, canViewDistressQueue],
  );

  useEffect(() => {
    void loadDashboard(false);
  }, [loadDashboard]);

  const earlyWarningForecasts = useMemo(
    () => activeForecasts.filter((f) => f.earlyWarningTriggered),
    [activeForecasts],
  );

  const openShelters = useMemo(
    () => shelters.filter((s) => s.status === 'OPEN' || s.status === 'PRE_OPENED'),
    [shelters],
  );

  const totalAvailableSpots = useMemo(
    () => openShelters.reduce((sum, s) => sum + s.availableSpots, 0),
    [openShelters],
  );

  const immediatePendingCount = useMemo(
    () => pendingDistress.filter((d) => d.flaggedImmediate).length,
    [pendingDistress],
  );

  if (loading) {
    return (
      <div className="loading-panel" role="status" aria-live="polite">
        <div className="spinner" aria-hidden="true" />
        <span>Loading overview...</span>
      </div>
    );
  }

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div>
          <h2 className="page-title">Operations Overview</h2>
          <p className="page-subtitle">
            {user ? `${user.name} · ${formatEnumLabel(user.role)}` : 'Current situational summary'}
          </p>
        </div>

        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => void loadDashboard(true)}
            disabled={refreshing}
          >
            <RefreshCw size={14} className={refreshing ? 'spin' : ''} aria-hidden="true" />
            <span>{refreshing ? 'Refreshing...' : 'Refresh'}</span>
          </button>
          <Link to="/disasters" className="btn btn-primary btn-sm">
            <PhoneCall size={14} aria-hidden="true" />
            <span>{isCitizen ? 'Report or request help' : 'Incidents & SOS'}</span>
          </Link>
        </div>
      </div>

      <ErrorBanner error={error} onRetry={() => void loadDashboard(false)} onDismiss={() => setError(null)} />

      {isStaff && summary ? (
        <section className="stats-grid" aria-label="Operational Summary">
          <div className={`stat-tile ${summary.criticalActiveIncidents > 0 ? 'stat-tile-danger' : 'stat-tile-info'}`}>
            <span className="stat-label">Active incidents</span>
            <span className="stat-value">{summary.activeIncidents}</span>
            <span className="stat-meta">
              {summary.criticalActiveIncidents} critical · {summary.totalIncidents} total
            </span>
          </div>

          <div
            className={`stat-tile ${
              summary.immediateFlaggedDistressRequests > 0
                ? 'stat-tile-danger'
                : summary.pendingDistressRequests > 0
                  ? 'stat-tile-warning'
                  : 'stat-tile-info'
            }`}
          >
            <span className="stat-label">Pending SOS calls</span>
            <span className="stat-value">{summary.pendingDistressRequests}</span>
            <span className="stat-meta">
              {summary.immediateFlaggedDistressRequests} flagged immediate
            </span>
          </div>

          <div className={`stat-tile ${summary.highRiskForecastsCount > 0 ? 'stat-tile-danger' : 'stat-tile-info'}`}>
            <span className="stat-label">Cyclone advisories</span>
            <span className="stat-value">{summary.activeCycloneForecasts}</span>
            <span className="stat-meta">
              {summary.highRiskForecastsCount} at &ge;75% risk
            </span>
          </div>

          <div className="stat-tile stat-tile-info">
            <span className="stat-label">Rescue teams ready</span>
            <span className="stat-value">
              {summary.availableRescueTeams} / {summary.totalRescueTeams}
            </span>
            <span className="stat-meta">
              {summary.deployedRescueTeams} deployed · {summary.completedMissions} completed
            </span>
          </div>

          <div
            className={`stat-tile ${
              summary.nearFullSheltersCount > 0 || summary.overallShelterOccupancyPercent >= 85
                ? 'stat-tile-warning'
                : 'stat-tile-info'
            }`}
          >
            <span className="stat-label">Shelter occupancy</span>
            <span className="stat-value">{summary.overallShelterOccupancyPercent.toFixed(1)}%</span>
            <span className="stat-meta">
              {summary.totalShelterOccupancy}/{summary.totalShelterCapacity} beds ·{' '}
              {summary.nearFullSheltersCount} near capacity
            </span>
          </div>

          <div className={`stat-tile ${summary.lowStockResourcesCount > 0 ? 'stat-tile-warning' : 'stat-tile-info'}`}>
            <span className="stat-label">Low-stock supplies</span>
            <span className="stat-value">{summary.lowStockResourcesCount}</span>
            <span className="stat-meta">
              {summary.totalResources} items · {summary.urgentMedicalEvacuees} urgent medical
            </span>
          </div>
        </section>
      ) : (
        <section className="stats-grid" aria-label="Local Safety Summary">
          <div className={`stat-tile ${activeDisasters.length > 0 ? 'stat-tile-danger' : 'stat-tile-success'}`}>
            <span className="stat-label">Active incidents</span>
            <span className="stat-value">{activeDisasters.length}</span>
            <span className="stat-meta">
              {activeDisasters.filter((d) => d.severity === 'CRITICAL').length} critical severity
            </span>
          </div>

          <div
            className={`stat-tile ${
              earlyWarningForecasts.length > 0 ? 'stat-tile-danger' : 'stat-tile-info'
            }`}
          >
            <span className="stat-label">Cyclone advisories</span>
            <span className="stat-value">{activeForecasts.length}</span>
            <span className="stat-meta">
              {earlyWarningForecasts.length} severe warning{earlyWarningForecasts.length === 1 ? '' : 's'}
            </span>
          </div>

          <div className="stat-tile stat-tile-success">
            <span className="stat-label">Open shelters</span>
            <span className="stat-value">{openShelters.length}</span>
            <span className="stat-meta">
              {totalAvailableSpots} spots available across {shelters.length} shelters
            </span>
          </div>

          <div className="stat-tile stat-tile-info">
            <span className="stat-label">My SOS requests</span>
            <span className="stat-value">{myDistress.length}</span>
            <span className="stat-meta">
              {myDistress.filter((d) => d.status === 'PENDING').length} awaiting dispatch
            </span>
          </div>
        </section>
      )}

      <div className="grid-2">
        <section className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <CloudLightning size={16} aria-hidden="true" />
                <span>Active Cyclone Advisories</span>
              </h3>
              <p className="card-subtitle">
                Forecasts at or above 75% probability trigger coastal warnings.
              </p>
            </div>
            <Link to="/cyclone" className="btn btn-secondary btn-sm">
              View forecasts
            </Link>
          </div>
          <div className="card-body">
            {activeForecasts.length === 0 ? (
              <div className="empty-state">
                No active cyclone advisories are currently posted.
              </div>
            ) : (
              <div className="stack-md">
                {activeForecasts.slice(0, 4).map((forecast) => (
                  <div
                    key={forecast.predictionId}
                    className={`alert-banner ${
                      forecast.earlyWarningTriggered ? 'alert-danger' : 'alert-info'
                    }`}
                    style={{ flexDirection: 'column', gap: '8px' }}
                  >
                    <div
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        width: '100%',
                        flexWrap: 'wrap',
                        gap: '8px',
                      }}
                    >
                      <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                        <strong>{forecast.region}</strong>
                        <StatusBadge value={forecast.predictedSeverity} size="sm" />
                        {forecast.earlyWarningTriggered && (
                          <StatusBadge
                            value="EARLY_WARNING"
                            tone="critical"
                            label="Early Warning"
                            size="sm"
                          />
                        )}
                      </div>
                      <strong className="tabular-nums">{forecast.cycloneProbabilityPercent}% chance</strong>
                    </div>

                    <p style={{ fontSize: '12.5px' }}>{forecast.riskSummary}</p>

                    <div
                      style={{
                        display: 'flex',
                        flexWrap: 'wrap',
                        gap: '14px',
                        fontSize: '12px',
                      }}
                    >
                      <span>
                        <strong>Landfall:</strong> {forecast.estimatedLandfallWindow}
                      </span>
                      <span>
                        <strong>Areas:</strong> {forecast.projectedImpactZones.join(', ') || 'Coastal belt'}
                      </span>
                      <span className="tabular-nums">
                        <strong>Beds needed:</strong> {forecast.recommendedShelterBeds.toLocaleString()}
                      </span>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </section>

        <section className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <Bell size={16} aria-hidden="true" />
                <span>Recent Alerts</span>
              </h3>
              <p className="card-subtitle">
                Notices sent to {user ? formatEnumLabel(user.role) : 'your role'} and public broadcasts.
              </p>
            </div>
            <span className="form-hint tabular-nums">{notifications.length} total</span>
          </div>
          <div className="card-body">
            {notifications.length === 0 ? (
              <div className="empty-state">
                No alerts have been posted for your role yet.
              </div>
            ) : (
              <div className="stack-md">
                {notifications.slice(0, 5).map((alert) => (
                  <div
                    key={alert.id}
                    style={{
                      border: '1px solid var(--border-subtle)',
                      borderRadius: 'var(--radius-sm)',
                      padding: '10px 12px',
                      background: 'var(--bg-surface-muted)',
                      display: 'flex',
                      flexDirection: 'column',
                      gap: '5px',
                    }}
                  >
                    <div
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: '8px',
                        flexWrap: 'wrap',
                      }}
                    >
                      <StatusBadge value={alert.type} size="sm" />
                      <span className="form-hint tabular-nums">{formatDateTime(alert.createdAt)}</span>
                    </div>
                    <strong style={{ fontSize: '13px' }}>{alert.title}</strong>
                    <p style={{ fontSize: '12.5px', color: 'var(--text-secondary)' }}>
                      {alert.message}
                    </p>
                    {isSafeWhatsappUrl(alert.whatsappUrl) && (
                      <div style={{ paddingTop: '2px' }}>
                        <a
                          href={alert.whatsappUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="btn btn-whatsapp btn-sm"
                        >
                          <MessageCircle size={13} aria-hidden="true" />
                          <span>Share on WhatsApp</span>
                          <ExternalLink size={12} aria-hidden="true" />
                        </a>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}
          </div>
        </section>
      </div>

      {canViewDistressQueue && (
        <section className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Pending Distress Queue</h3>
              <p className="card-subtitle">
                {immediatePendingCount > 0
                  ? `${immediatePendingCount} request(s) flagged for immediate dispatch.`
                  : 'Incoming calls ordered by urgency.'}
              </p>
            </div>
            <div className="header-actions">
              <Link to="/disasters?tab=distress" className="btn btn-secondary btn-sm">
                All calls
              </Link>
              <Link to="/rescue" className="btn btn-primary btn-sm">
                Open dispatch
              </Link>
            </div>
          </div>
          {pendingDistress.length === 0 ? (
            <div className="empty-state">
              No pending distress calls in queue right now.
            </div>
          ) : (
            <div className="table-container">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>Priority</th>
                    <th>Caller</th>
                    <th>Location</th>
                    <th>Details</th>
                    <th>Status</th>
                    <th>Submitted</th>
                  </tr>
                </thead>
                <tbody>
                  {pendingDistress.slice(0, 6).map((req) => (
                    <tr key={req.id} className={req.flaggedImmediate ? 'row-urgent' : ''}>
                      <td>#{req.id}</td>
                      <td>
                        <div className="table-actions">
                          <StatusBadge value={req.urgency} size="sm" />
                          {req.flaggedImmediate && (
                            <StatusBadge value="IMMEDIATE" label="Immediate" size="sm" />
                          )}
                        </div>
                      </td>
                      <td>
                        <div style={{ fontWeight: 600 }}>{req.callerName}</div>
                        {req.contactPhone && <div className="form-hint">{req.contactPhone}</div>}
                      </td>
                      <td>{req.location}</td>
                      <td style={{ maxWidth: '300px' }}>
                        <div>{req.description}</div>
                        {req.disasterTitle && (
                          <div className="form-hint">Incident: {req.disasterTitle}</div>
                        )}
                      </td>
                      <td>
                        <StatusBadge value={req.status} size="sm" />
                      </td>
                      <td className="form-hint">{formatDateTime(req.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      {user?.role === 'RESOURCE_MANAGER' && (
        <section className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Estimated Supply Demand</h3>
              <p className="card-subtitle">
                Recommended stock levels based on active cyclone advisories.
              </p>
            </div>
            <Link to="/resources" className="btn btn-primary btn-sm">
              Manage inventory
            </Link>
          </div>
          {activeForecasts.length === 0 ? (
            <div className="empty-state">
              No active cyclone demand projections. Review warehouse stock on the Relief Supplies page.
            </div>
          ) : (
            <div className="table-container">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Region</th>
                    <th>Severity</th>
                    <th>Food packets</th>
                    <th>Water (L)</th>
                    <th>Medical kits</th>
                    <th>Shelter beds</th>
                  </tr>
                </thead>
                <tbody>
                  {activeForecasts.map((f) => (
                    <tr key={f.predictionId}>
                      <td>
                        <strong>{f.region}</strong>
                      </td>
                      <td>
                        <StatusBadge value={f.predictedSeverity} size="sm" />
                      </td>
                      <td>{f.recommendedFoodPackets.toLocaleString()}</td>
                      <td>{f.recommendedWaterLiters.toLocaleString()}</td>
                      <td>{f.recommendedMedicalKits.toLocaleString()}</td>
                      <td>{f.recommendedShelterBeds.toLocaleString()}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      {isCitizen && (
        <div className="grid-2">
          <section className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">My Distress Calls</h3>
                <p className="card-subtitle">Status of emergency requests you submitted.</p>
              </div>
              <Link to="/disasters?tab=distress" className="btn btn-primary btn-sm">
                New SOS request
              </Link>
            </div>
            {myDistress.length === 0 ? (
              <div className="empty-state">
                You haven&apos;t submitted any distress requests yet.
              </div>
            ) : (
              <div className="table-container">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>ID</th>
                      <th>Location</th>
                      <th>Priority</th>
                      <th>Status</th>
                      <th>Submitted</th>
                    </tr>
                  </thead>
                  <tbody>
                    {myDistress.slice(0, 5).map((req) => (
                      <tr key={req.id} className={req.flaggedImmediate ? 'row-urgent' : ''}>
                        <td>#{req.id}</td>
                        <td>
                          <div style={{ fontWeight: 600 }}>{req.location}</div>
                          <div className="form-hint">{req.description}</div>
                        </td>
                        <td>
                          <div className="table-actions">
                            <StatusBadge value={req.urgency} size="sm" />
                            {req.flaggedImmediate && (
                              <StatusBadge value="IMMEDIATE" label="Immediate" size="sm" />
                            )}
                          </div>
                        </td>
                        <td>
                          <StatusBadge value={req.status} size="sm" />
                        </td>
                        <td className="form-hint">{formatDateTime(req.createdAt)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          <section className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">Available Shelters</h3>
                <p className="card-subtitle">
                  {openShelters.length} open shelter(s) with {totalAvailableSpots} spots free.
                </p>
              </div>
              <Link to="/shelters" className="btn btn-secondary btn-sm">
                View all shelters
              </Link>
            </div>
            {shelters.length === 0 ? (
              <div className="empty-state">No shelters registered yet.</div>
            ) : (
              <div className="table-container">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Shelter</th>
                      <th>Location</th>
                      <th>Open spots</th>
                      <th>Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {shelters.slice(0, 5).map((shelter) => (
                      <tr key={shelter.id}>
                        <td>
                          <div style={{ fontWeight: 600 }}>{shelter.name}</div>
                          <div className="form-hint">Contact: {shelter.contactPerson}</div>
                        </td>
                        <td>{shelter.location}</td>
                        <td>
                          <strong>{shelter.availableSpots}</strong> / {shelter.maxCapacity}
                        </td>
                        <td>
                          <StatusBadge value={shelter.status} size="sm" />
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </div>
      )}
    </div>
  );
}

export default DashboardPage;
