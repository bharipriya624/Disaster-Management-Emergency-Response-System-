import { useCallback, useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  AlertOctagon,
  Filter,
  Flame,
  PhoneCall,
  PlusCircle,
  RefreshCw,
  Siren,
} from 'lucide-react';
import { disasterApi, distressApi } from '../api/endpoints';
import { ErrorBanner } from '../components/ErrorBanner';
import { StatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import {
  DISASTER_STATUSES,
  DISASTER_TYPES,
  DISTRESS_STATUSES,
  SEVERITY_LEVELS,
  URGENCY_LEVELS,
} from '../types/api';
import type {
  DisasterResponse,
  DisasterStatus,
  DisasterType,
  DistressResponse,
  DistressStatus,
  SeverityLevel,
  UrgencyLevel,
} from '../types/api';
import { formatDateTime, formatEnumLabel } from '../utils/format';

export function DisastersPage() {
  const { user, hasRole } = useAuth();

  const canCreateIncident = hasRole('AUTHORITY', 'RESCUE_LEAD', 'COORDINATOR', 'CITIZEN');
  const canUpdateIncidentStatus = hasRole('AUTHORITY');

  const canSubmitDistress = hasRole('CITIZEN', 'AUTHORITY', 'RESCUE_LEAD', 'COORDINATOR');
  const canViewAllDistress = hasRole('AUTHORITY', 'RESCUE_LEAD', 'COORDINATOR');
  const canUpdateDistressStatus = hasRole('AUTHORITY', 'RESCUE_LEAD');
  const isCitizen = user?.role === 'CITIZEN';

  const [searchParams, setSearchParams] = useSearchParams();
  const initialTab = searchParams.get('tab') === 'distress' ? 'distress' : 'incidents';
  const [activeTab, setActiveTab] = useState<'incidents' | 'distress'>(initialTab);

  const [incidents, setIncidents] = useState<DisasterResponse[]>([]);
  const [activeIncidentOptions, setActiveIncidentOptions] = useState<DisasterResponse[]>([]);
  const [incidentsLoading, setIncidentsLoading] = useState(true);
  const [incidentsError, setIncidentsError] = useState<unknown>(null);

  const [statusFilter, setStatusFilter] = useState<DisasterStatus | ''>('');
  const [severityFilter, setSeverityFilter] = useState<SeverityLevel | ''>('');
  const [locationFilter, setLocationFilter] = useState('');
  const [debouncedLocationFilter, setDebouncedLocationFilter] = useState('');

  const [title, setTitle] = useState('');
  const [disasterType, setDisasterType] = useState<DisasterType>('CYCLONE');
  const [incidentLocation, setIncidentLocation] = useState('');
  const [severity, setSeverity] = useState<SeverityLevel>('HIGH');
  const [incidentDescription, setIncidentDescription] = useState('');
  const [creatingIncident, setCreatingIncident] = useState(false);
  const [createIncidentError, setCreateIncidentError] = useState<unknown>(null);
  const [incidentSuccess, setIncidentSuccess] = useState<string | null>(null);
  const [updatingIncidentId, setUpdatingIncidentId] = useState<number | null>(null);

  const [distressList, setDistressList] = useState<DistressResponse[]>([]);
  const [distressLoading, setDistressLoading] = useState(true);
  const [distressError, setDistressError] = useState<unknown>(null);

  const [distressStatusFilter, setDistressStatusFilter] = useState<DistressStatus | ''>('');
  const [immediateFilter, setImmediateFilter] = useState<'all' | 'immediate' | 'standard'>('all');
  const [distressLocationFilter, setDistressLocationFilter] = useState('');
  const [debouncedDistressLocationFilter, setDebouncedDistressLocationFilter] = useState('');

  const [linkedIncidentId, setLinkedIncidentId] = useState<string>('');
  const [callerName, setCallerName] = useState('');
  const [contactPhone, setContactPhone] = useState('');
  const [distressLocation, setDistressLocation] = useState('');
  const [distressDescription, setDistressDescription] = useState('');
  const [urgency, setUrgency] = useState<UrgencyLevel>('HIGH');
  const [submittingDistress, setSubmittingDistress] = useState(false);
  const [submitDistressError, setSubmitDistressError] = useState<unknown>(null);
  const [distressSuccess, setDistressSuccess] = useState<string | null>(null);
  const [updatingDistressId, setUpdatingDistressId] = useState<number | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedLocationFilter(locationFilter);
    }, 250);
    return () => window.clearTimeout(timer);
  }, [locationFilter]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedDistressLocationFilter(distressLocationFilter);
    }, 250);
    return () => window.clearTimeout(timer);
  }, [distressLocationFilter]);

  const loadActiveIncidentOptions = useCallback(async () => {
    try {
      const activeOnly = await disasterApi.list({ status: 'ACTIVE' });
      setActiveIncidentOptions(activeOnly);
    } catch {
      // Optional dropdown enrichment
    }
  }, []);

  const loadIncidents = useCallback(async () => {
    setIncidentsLoading(true);
    setIncidentsError(null);
    try {
      const filtered = await disasterApi.list({
        status: statusFilter || undefined,
        severity: severityFilter || undefined,
        location: debouncedLocationFilter.trim() || undefined,
      });
      setIncidents(filtered);
    } catch (err) {
      setIncidentsError(err);
    } finally {
      setIncidentsLoading(false);
    }
  }, [statusFilter, severityFilter, debouncedLocationFilter]);

  const loadDistress = useCallback(async () => {
    if (!canViewAllDistress && !isCitizen) {
      setDistressList([]);
      setDistressLoading(false);
      return;
    }

    setDistressLoading(true);
    setDistressError(null);
    try {
      if (canViewAllDistress) {
        const flaggedParam =
          immediateFilter === 'immediate'
            ? true
            : immediateFilter === 'standard'
              ? false
              : undefined;
        const data = await distressApi.list({
          status: distressStatusFilter || undefined,
          flaggedImmediate: flaggedParam,
          location: debouncedDistressLocationFilter.trim() || undefined,
        });
        setDistressList(data);
      } else {
        const mine = await distressApi.listMy();
        setDistressList(mine);
      }
    } catch (err) {
      setDistressError(err);
    } finally {
      setDistressLoading(false);
    }
  }, [
    canViewAllDistress,
    isCitizen,
    distressStatusFilter,
    immediateFilter,
    debouncedDistressLocationFilter,
  ]);

  useEffect(() => {
    void loadActiveIncidentOptions();
  }, [loadActiveIncidentOptions]);

  useEffect(() => {
    void loadIncidents();
  }, [loadIncidents]);

  useEffect(() => {
    void loadDistress();
  }, [loadDistress]);

  function handleSelectTab(tab: 'incidents' | 'distress') {
    setActiveTab(tab);
    setSearchParams(tab === 'distress' ? { tab: 'distress' } : {}, { replace: true });
  }

  useEffect(() => {
    const paramTab = searchParams.get('tab');
    if (paramTab === 'distress') {
      setActiveTab('distress');
    } else if (paramTab === 'incidents') {
      setActiveTab('incidents');
    }
  }, [searchParams]);

  async function handleCreateIncident(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setCreateIncidentError(null);
    setIncidentSuccess(null);

    if (!title.trim() || !incidentLocation.trim() || !incidentDescription.trim()) {
      setCreateIncidentError('Title, location, and description are all required.');
      return;
    }

    setCreatingIncident(true);
    try {
      const created = await disasterApi.report({
        title: title.trim(),
        disasterType,
        location: incidentLocation.trim(),
        severity,
        description: incidentDescription.trim(),
      });
      setTitle('');
      setIncidentLocation('');
      setIncidentDescription('');
      setIncidentSuccess(
        created.severity === 'CRITICAL'
          ? `Critical incident #${created.id} logged. Rescue alerts and overlapping SOS requests have been prioritized.`
          : `Incident #${created.id} ("${created.title}") has been reported.`,
      );
      await Promise.all([loadIncidents(), loadActiveIncidentOptions(), loadDistress()]);
    } catch (err) {
      setCreateIncidentError(err);
    } finally {
      setCreatingIncident(false);
    }
  }

  async function handleIncidentStatusChange(id: number, nextStatus: DisasterStatus) {
    setIncidentsError(null);
    setIncidentSuccess(null);
    setUpdatingIncidentId(id);
    try {
      const updated = await disasterApi.updateStatus(id, { status: nextStatus });
      setIncidentSuccess(`Incident #${updated.id} status changed to ${formatEnumLabel(updated.status)}.`);
      await Promise.all([loadIncidents(), loadActiveIncidentOptions()]);
    } catch (err) {
      setIncidentsError(err);
    } finally {
      setUpdatingIncidentId(null);
    }
  }

  async function handleSubmitDistress(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitDistressError(null);
    setDistressSuccess(null);

    if (!callerName.trim() || !distressLocation.trim() || !distressDescription.trim()) {
      setSubmitDistressError('Caller name, location, and emergency details are required.');
      return;
    }

    setSubmittingDistress(true);
    try {
      const parsedIncidentId = linkedIncidentId ? Number(linkedIncidentId) : null;
      const created = await distressApi.submit({
        disasterIncidentId: parsedIncidentId,
        callerName: callerName.trim(),
        contactPhone: contactPhone.trim() || null,
        location: distressLocation.trim(),
        description: distressDescription.trim(),
        urgency,
      });
      setCallerName('');
      setContactPhone('');
      setDistressLocation('');
      setDistressDescription('');
      setLinkedIncidentId('');
      setDistressSuccess(
        created.flaggedImmediate
          ? `Distress request #${created.id} received and flagged for immediate rescue dispatch.`
          : `Distress request #${created.id} submitted to the dispatch queue.`,
      );
      await loadDistress();
    } catch (err) {
      setSubmitDistressError(err);
    } finally {
      setSubmittingDistress(false);
    }
  }

  async function handleDistressStatusChange(id: number, nextStatus: DistressStatus) {
    setDistressError(null);
    setDistressSuccess(null);
    setUpdatingDistressId(id);
    try {
      const updated = await distressApi.updateStatus(id, { status: nextStatus });
      setDistressSuccess(`Request #${updated.id} marked ${formatEnumLabel(updated.status)}.`);
      await loadDistress();
    } catch (err) {
      setDistressError(err);
    } finally {
      setUpdatingDistressId(null);
    }
  }

  const immediateCount = distressList.filter((d) => d.flaggedImmediate).length;

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div>
          <h2 className="page-title">Incidents &amp; Distress Requests</h2>
          <p className="page-subtitle">
            Track active hazards, submit emergency rescue requests, and triage incoming calls.
          </p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => {
              void loadIncidents();
              void loadActiveIncidentOptions();
              void loadDistress();
            }}
          >
            <RefreshCw size={14} aria-hidden="true" />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      <div className="tabs" role="tablist" aria-label="Incidents and Distress Sections">
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'incidents'}
          className={`tab-btn ${activeTab === 'incidents' ? 'active' : ''}`}
          onClick={() => handleSelectTab('incidents')}
        >
          <Flame size={14} style={{ marginRight: '6px', verticalAlign: 'text-bottom' }} aria-hidden="true" />
          Disaster incidents ({incidents.length})
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'distress'}
          className={`tab-btn ${activeTab === 'distress' ? 'active' : ''}`}
          onClick={() => handleSelectTab('distress')}
        >
          <Siren size={14} style={{ marginRight: '6px', verticalAlign: 'text-bottom' }} aria-hidden="true" />
          {isCitizen ? `My SOS calls (${distressList.length})` : `Distress queue (${distressList.length})`}
        </button>
      </div>

      {activeTab === 'incidents' ? (
        <div className={canCreateIncident ? 'split-layout' : 'stack-md'}>
          <section className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <AlertOctagon size={16} aria-hidden="true" />
                  <span>Reported Incidents</span>
                </h3>
                <p className="card-subtitle">
                  {canUpdateIncidentStatus
                    ? 'Authority accounts can update incident status directly from the table.'
                    : 'Filter reported hazards by status, severity, or area.'}
                </p>
              </div>
            </div>

            <div className="card-body stack-md">
              <div className="filter-bar">
                <div className="form-group">
                  <label htmlFor="incident-filter-status" className="form-label">
                    Status
                  </label>
                  <select
                    id="incident-filter-status"
                    className="form-select"
                    value={statusFilter}
                    onChange={(e) => setStatusFilter(e.target.value as DisasterStatus | '')}
                  >
                    <option value="">All statuses</option>
                    {DISASTER_STATUSES.map((s) => (
                      <option key={s} value={s}>
                        {formatEnumLabel(s)}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="form-group">
                  <label htmlFor="incident-filter-severity" className="form-label">
                    Severity
                  </label>
                  <select
                    id="incident-filter-severity"
                    className="form-select"
                    value={severityFilter}
                    onChange={(e) => setSeverityFilter(e.target.value as SeverityLevel | '')}
                  >
                    <option value="">All severities</option>
                    {SEVERITY_LEVELS.map((s) => (
                      <option key={s} value={s}>
                        {formatEnumLabel(s)}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="form-group" style={{ flex: 1, minWidth: '170px' }}>
                  <label htmlFor="incident-filter-location" className="form-label">
                    Location
                  </label>
                  <input
                    id="incident-filter-location"
                    type="text"
                    className="form-control"
                    value={locationFilter}
                    onChange={(e) => setLocationFilter(e.target.value)}
                    placeholder="Ward 14, East Coast..."
                  />
                </div>

                {(statusFilter || severityFilter || locationFilter) && (
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm"
                    onClick={() => {
                      setStatusFilter('');
                      setSeverityFilter('');
                      setLocationFilter('');
                      setDebouncedLocationFilter('');
                    }}
                  >
                    <Filter size={13} aria-hidden="true" />
                    <span>Reset</span>
                  </button>
                )}
              </div>

              {incidentSuccess && (
                <div className="alert-banner alert-success" role="status">
                  <span>{incidentSuccess}</span>
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm"
                    onClick={() => setIncidentSuccess(null)}
                  >
                    Dismiss
                  </button>
                </div>
              )}

              <ErrorBanner
                error={incidentsError}
                onRetry={() => void loadIncidents()}
                onDismiss={() => setIncidentsError(null)}
              />

              {incidentsLoading ? (
                <div className="loading-panel" role="status" aria-live="polite">
                  <div className="spinner" aria-hidden="true" />
                  <span>Loading incidents...</span>
                </div>
              ) : incidents.length === 0 ? (
                <div className="empty-state">
                  No disaster incidents match the selected filters.
                </div>
              ) : (
                <div className="table-container">
                  <table className="data-table">
                    <thead>
                      <tr>
                        <th>ID</th>
                        <th>Incident</th>
                        <th>Type &amp; area</th>
                        <th>Severity</th>
                        <th>Status</th>
                        <th>Reported by</th>
                      </tr>
                    </thead>
                    <tbody>
                      {incidents.map((incident) => (
                        <tr
                          key={incident.id}
                          className={
                            incident.severity === 'CRITICAL' && incident.status === 'ACTIVE'
                              ? 'row-urgent'
                              : ''
                          }
                        >
                          <td>#{incident.id}</td>
                          <td style={{ maxWidth: '280px' }}>
                            <div style={{ fontWeight: 600 }}>{incident.title}</div>
                            <div className="form-hint">{incident.description}</div>
                          </td>
                          <td>
                            <div style={{ fontWeight: 500 }}>{formatEnumLabel(incident.disasterType)}</div>
                            <div className="form-hint">{incident.location}</div>
                          </td>
                          <td>
                            <StatusBadge value={incident.severity} size="sm" />
                          </td>
                          <td>
                            {canUpdateIncidentStatus ? (
                              <select
                                className="form-select"
                                aria-label={`Status for incident ${incident.id}`}
                                value={incident.status}
                                disabled={updatingIncidentId === incident.id}
                                onChange={(e) =>
                                  void handleIncidentStatusChange(
                                    incident.id,
                                    e.target.value as DisasterStatus,
                                  )
                                }
                                style={{ minWidth: '125px', padding: '5px 8px', fontSize: '12.5px' }}
                              >
                                {DISASTER_STATUSES.map((statusOpt) => (
                                  <option key={statusOpt} value={statusOpt}>
                                    {formatEnumLabel(statusOpt)}
                                  </option>
                                ))}
                              </select>
                            ) : (
                              <StatusBadge value={incident.status} size="sm" />
                            )}
                          </td>
                          <td>
                            <div>{incident.reportedByName || 'System'}</div>
                            <div className="form-hint">{formatDateTime(incident.createdAt)}</div>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </section>

          {canCreateIncident && (
            <section className="card">
              <div className="card-header">
                <div>
                  <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    <PlusCircle size={16} aria-hidden="true" />
                    <span>Report an Incident</span>
                  </h3>
                  <p className="card-subtitle">
                    Duplicate reports for the same hazard and area within 6 hours are prevented.
                  </p>
                </div>
              </div>
              <div className="card-body stack-md">
                <ErrorBanner
                  error={createIncidentError}
                  onDismiss={() => setCreateIncidentError(null)}
                />

                <form onSubmit={(e) => void handleCreateIncident(e)} className="form-grid" noValidate>
                  <div className="form-group">
                    <label htmlFor="incident-title" className="form-label">
                      Title
                    </label>
                    <input
                      id="incident-title"
                      type="text"
                      className="form-control"
                      value={title}
                      onChange={(e) => setTitle(e.target.value)}
                      placeholder="Coastal embankment breach"
                      maxLength={180}
                      required
                    />
                  </div>

                  <div className="form-row">
                    <div className="form-group">
                      <label htmlFor="incident-type" className="form-label">
                        Hazard type
                      </label>
                      <select
                        id="incident-type"
                        className="form-select"
                        value={disasterType}
                        onChange={(e) => setDisasterType(e.target.value as DisasterType)}
                      >
                        {DISASTER_TYPES.map((t) => (
                          <option key={t} value={t}>
                            {formatEnumLabel(t)}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="form-group">
                      <label htmlFor="incident-severity" className="form-label">
                        Severity
                      </label>
                      <select
                        id="incident-severity"
                        className="form-select"
                        value={severity}
                        onChange={(e) => setSeverity(e.target.value as SeverityLevel)}
                      >
                        {SEVERITY_LEVELS.map((s) => (
                          <option key={s} value={s}>
                            {formatEnumLabel(s)}
                          </option>
                        ))}
                      </select>
                    </div>
                  </div>

                  <div className="form-group">
                    <label htmlFor="incident-location" className="form-label">
                      Location or ward
                    </label>
                    <input
                      id="incident-location"
                      type="text"
                      className="form-control"
                      value={incidentLocation}
                      onChange={(e) => setIncidentLocation(e.target.value)}
                      placeholder="Ward 14 - East Coast"
                      maxLength={180}
                      required
                    />
                  </div>

                  <div className="form-group">
                    <label htmlFor="incident-description" className="form-label">
                      Situation details
                    </label>
                    <textarea
                      id="incident-description"
                      className="form-textarea"
                      value={incidentDescription}
                      onChange={(e) => setIncidentDescription(e.target.value)}
                      placeholder="Describe affected roads, water levels, or people needing assistance..."
                      maxLength={2000}
                      required
                    />
                  </div>

                  <button type="submit" className="btn btn-primary" disabled={creatingIncident}>
                    <AlertOctagon size={15} aria-hidden="true" />
                    <span>{creatingIncident ? 'Submitting...' : 'Submit report'}</span>
                  </button>
                </form>
              </div>
            </section>
          )}
        </div>
      ) : (
        <div className={canSubmitDistress ? 'split-layout' : 'stack-md'}>
          <section className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <Siren size={16} aria-hidden="true" />
                  <span>
                    {canViewAllDistress
                      ? 'Emergency Distress Queue'
                      : isCitizen
                        ? 'My Submitted SOS Calls'
                        : 'Distress Queue'}
                  </span>
                </h3>
                <p className="card-subtitle">
                  {canViewAllDistress
                    ? `${immediateCount} immediate-priority request(s) in current view.`
                    : isCitizen
                      ? 'Track dispatch progress on emergency calls you submitted.'
                      : 'Distress triage is handled by dispatch and rescue personnel.'}
                </p>
              </div>
            </div>

            <div className="card-body stack-md">
              {canViewAllDistress && (
                <div className="filter-bar">
                  <div className="form-group">
                    <label htmlFor="distress-filter-status" className="form-label">
                      Status
                    </label>
                    <select
                      id="distress-filter-status"
                      className="form-select"
                      value={distressStatusFilter}
                      onChange={(e) => setDistressStatusFilter(e.target.value as DistressStatus | '')}
                    >
                      <option value="">All statuses</option>
                      {DISTRESS_STATUSES.map((s) => (
                        <option key={s} value={s}>
                          {formatEnumLabel(s)}
                        </option>
                      ))}
                    </select>
                  </div>

                  <div className="form-group">
                    <label htmlFor="distress-filter-immediate" className="form-label">
                      Priority flag
                    </label>
                    <select
                      id="distress-filter-immediate"
                      className="form-select"
                      value={immediateFilter}
                      onChange={(e) =>
                        setImmediateFilter(e.target.value as 'all' | 'immediate' | 'standard')
                      }
                    >
                      <option value="all">All requests</option>
                      <option value="immediate">Immediate only</option>
                      <option value="standard">Standard only</option>
                    </select>
                  </div>

                  <div className="form-group" style={{ flex: 1, minWidth: '170px' }}>
                    <label htmlFor="distress-filter-location" className="form-label">
                      Location
                    </label>
                    <input
                      id="distress-filter-location"
                      type="text"
                      className="form-control"
                      value={distressLocationFilter}
                      onChange={(e) => setDistressLocationFilter(e.target.value)}
                      placeholder="Filter by location..."
                    />
                  </div>

                  {(distressStatusFilter || immediateFilter !== 'all' || distressLocationFilter) && (
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => {
                        setDistressStatusFilter('');
                        setImmediateFilter('all');
                        setDistressLocationFilter('');
                        setDebouncedDistressLocationFilter('');
                      }}
                    >
                      <Filter size={13} aria-hidden="true" />
                      <span>Reset</span>
                    </button>
                  )}
                </div>
              )}

              {distressSuccess && (
                <div className="alert-banner alert-success" role="status">
                  <span>{distressSuccess}</span>
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm"
                    onClick={() => setDistressSuccess(null)}
                  >
                    Dismiss
                  </button>
                </div>
              )}

              <ErrorBanner
                error={distressError}
                onRetry={() => void loadDistress()}
                onDismiss={() => setDistressError(null)}
              />

              {!canViewAllDistress && !isCitizen ? (
                <div className="alert-banner alert-info">
                  <span>
                    As <strong>{user ? formatEnumLabel(user.role) : 'Staff'}</strong>, you can review
                    active incidents on the first tab or manage inventory under Relief Supplies.
                  </span>
                </div>
              ) : distressLoading ? (
                <div className="loading-panel" role="status" aria-live="polite">
                  <div className="spinner" aria-hidden="true" />
                  <span>Loading distress calls...</span>
                </div>
              ) : distressList.length === 0 ? (
                <div className="empty-state">
                  {isCitizen
                    ? 'You have not submitted any distress requests yet.'
                    : 'No distress requests match the active filters.'}
                </div>
              ) : (
                <div className="table-container">
                  <table className="data-table">
                    <thead>
                      <tr>
                        <th>ID</th>
                        <th>Priority</th>
                        <th>Caller</th>
                        <th>Location &amp; incident</th>
                        <th>Details</th>
                        <th>Status</th>
                      </tr>
                    </thead>
                    <tbody>
                      {distressList.map((req) => (
                        <tr key={req.id} className={req.flaggedImmediate ? 'row-urgent' : ''}>
                          <td>#{req.id}</td>
                          <td>
                            <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                              <StatusBadge value={req.urgency} size="sm" />
                              {req.flaggedImmediate && (
                                <StatusBadge value="IMMEDIATE" label="Immediate" size="sm" />
                              )}
                            </div>
                          </td>
                          <td>
                            <div style={{ fontWeight: 600 }}>{req.callerName}</div>
                            {req.contactPhone && (
                              <div className="form-hint">{req.contactPhone}</div>
                            )}
                            <div className="form-hint">{formatDateTime(req.createdAt)}</div>
                          </td>
                          <td>
                            <div style={{ fontWeight: 500 }}>{req.location}</div>
                            {req.disasterTitle && (
                              <div className="form-hint">
                                #{req.disasterIncidentId}: {req.disasterTitle}
                              </div>
                            )}
                          </td>
                          <td style={{ maxWidth: '280px' }}>{req.description}</td>
                          <td>
                            {canUpdateDistressStatus ? (
                              <select
                                className="form-select"
                                aria-label={`Distress status for request ${req.id}`}
                                value={req.status}
                                disabled={updatingDistressId === req.id}
                                onChange={(e) =>
                                  void handleDistressStatusChange(
                                    req.id,
                                    e.target.value as DistressStatus,
                                  )
                                }
                                style={{ minWidth: '128px', padding: '5px 8px', fontSize: '12.5px' }}
                              >
                                {DISTRESS_STATUSES.map((statusOpt) => (
                                  <option key={statusOpt} value={statusOpt}>
                                    {formatEnumLabel(statusOpt)}
                                  </option>
                                ))}
                              </select>
                            ) : (
                              <StatusBadge value={req.status} size="sm" />
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </section>

          {canSubmitDistress && (
            <section className="card">
              <div className="card-header">
                <div>
                  <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    <PhoneCall size={16} aria-hidden="true" />
                    <span>Request Emergency Rescue</span>
                  </h3>
                  <p className="card-subtitle">
                    Critical calls or requests near a critical incident are marked immediate.
                  </p>
                </div>
              </div>
              <div className="card-body stack-md">
                <ErrorBanner
                  error={submitDistressError}
                  onDismiss={() => setSubmitDistressError(null)}
                />

                <form onSubmit={(e) => void handleSubmitDistress(e)} className="form-grid" noValidate>
                  <div className="form-group">
                    <label htmlFor="distress-incident" className="form-label">
                      Related incident (optional)
                    </label>
                    <select
                      id="distress-incident"
                      className="form-select"
                      value={linkedIncidentId}
                      onChange={(e) => setLinkedIncidentId(e.target.value)}
                    >
                      <option value="">Standalone emergency request</option>
                      {activeIncidentOptions.map((inc) => (
                        <option key={inc.id} value={inc.id}>
                          #{inc.id} — {inc.title} ({inc.location}, {formatEnumLabel(inc.severity)})
                        </option>
                      ))}
                    </select>
                  </div>

                  <div className="form-row">
                    <div className="form-group">
                      <label htmlFor="distress-caller" className="form-label">
                        Caller name
                      </label>
                      <input
                        id="distress-caller"
                        type="text"
                        className="form-control"
                        value={callerName}
                        onChange={(e) => setCallerName(e.target.value)}
                        placeholder="Person needing help"
                        maxLength={120}
                        required
                      />
                    </div>

                    <div className="form-group">
                      <label htmlFor="distress-phone" className="form-label">
                        Phone number (optional)
                      </label>
                      <input
                        id="distress-phone"
                        type="text"
                        className="form-control"
                        value={contactPhone}
                        onChange={(e) => setContactPhone(e.target.value)}
                        placeholder="+91-98765-43210"
                        maxLength={40}
                      />
                    </div>
                  </div>

                  <div className="form-row">
                    <div className="form-group">
                      <label htmlFor="distress-location" className="form-label">
                        Location or landmark
                      </label>
                      <input
                        id="distress-location"
                        type="text"
                        className="form-control"
                        value={distressLocation}
                        onChange={(e) => setDistressLocation(e.target.value)}
                        placeholder="Ward 14 Fisherman Colony"
                        maxLength={180}
                        required
                      />
                    </div>

                    <div className="form-group">
                      <label htmlFor="distress-urgency" className="form-label">
                        Urgency
                      </label>
                      <select
                        id="distress-urgency"
                        className="form-select"
                        value={urgency}
                        onChange={(e) => setUrgency(e.target.value as UrgencyLevel)}
                      >
                        {URGENCY_LEVELS.map((u) => (
                          <option key={u} value={u}>
                            {formatEnumLabel(u)}
                          </option>
                        ))}
                      </select>
                    </div>
                  </div>

                  <div className="form-group">
                    <label htmlFor="distress-description" className="form-label">
                      What assistance is needed?
                    </label>
                    <textarea
                      id="distress-description"
                      className="form-textarea"
                      value={distressDescription}
                      onChange={(e) => setDistressDescription(e.target.value)}
                      placeholder="Number of stranded people, medical conditions, water depth..."
                      maxLength={1500}
                      required
                    />
                  </div>

                  <button type="submit" className="btn btn-danger" disabled={submittingDistress}>
                    <Siren size={15} aria-hidden="true" />
                    <span>
                      {submittingDistress ? 'Sending SOS...' : 'Send distress request'}
                    </span>
                  </button>
                </form>
              </div>
            </section>
          )}
        </div>
      )}
    </div>
  );
}

export default DisastersPage;
