import { useCallback, useEffect, useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import {
  ArrowRight,
  CheckCircle2,
  Plus,
  RefreshCw,
  Send,
  Truck,
  Users,
} from 'lucide-react';
import { distressApi, rescueApi } from '../api/endpoints';
import { ErrorBanner } from '../components/ErrorBanner';
import { StatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import {
  MISSION_STATUSES,
  RESCUE_TEAM_STATUSES,
  URGENCY_LEVELS,
} from '../types/api';
import type {
  DistressResponse,
  MissionStatus,
  RescueMissionResponse,
  RescueTeamResponse,
  RescueTeamStatus,
  UrgencyLevel,
} from '../types/api';
import { formatDateTime, formatEnumLabel } from '../utils/format';

interface MissionDraft {
  status: MissionStatus;
  rescuedCount: string;
  fieldNotes: string;
}

function getNextMissionStatus(current: MissionStatus): MissionStatus {
  switch (current) {
    case 'ASSIGNED':
      return 'EN_ROUTE';
    case 'EN_ROUTE':
      return 'IN_PROGRESS';
    case 'IN_PROGRESS':
      return 'COMPLETED';
    case 'COMPLETED':
      return 'COMPLETED';
  }
}

function getForwardMissionStatuses(current: MissionStatus): MissionStatus[] {
  const startIdx = MISSION_STATUSES.indexOf(current);
  if (startIdx < 0) {
    return [...MISSION_STATUSES];
  }
  return MISSION_STATUSES.slice(startIdx);
}

export function RescuePage() {
  const { hasRole } = useAuth();
  const isAuthority = hasRole('AUTHORITY');
  const canUpdateStatuses = hasRole('AUTHORITY', 'RESCUE_LEAD');

  const [teams, setTeams] = useState<RescueTeamResponse[]>([]);
  const [allTeams, setAllTeams] = useState<RescueTeamResponse[]>([]);
  const [pendingDistress, setPendingDistress] = useState<DistressResponse[]>([]);
  const [missions, setMissions] = useState<RescueMissionResponse[]>([]);

  const [teamStatusFilter, setTeamStatusFilter] = useState<RescueTeamStatus | ''>('');
  const [missionStatusFilter, setMissionStatusFilter] = useState<MissionStatus | ''>('');
  const [missionTeamFilter, setMissionTeamFilter] = useState<string>('');

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [teamName, setTeamName] = useState('');
  const [specialization, setSpecialization] = useState('');
  const [baseZone, setBaseZone] = useState('');
  const [memberCount, setMemberCount] = useState('8');
  const [leadUserId, setLeadUserId] = useState('');
  const [submittingTeam, setSubmittingTeam] = useState(false);

  const [teamStatusDrafts, setTeamStatusDrafts] = useState<Record<number, RescueTeamStatus>>({});
  const [updatingTeamId, setUpdatingTeamId] = useState<number | null>(null);

  const [dispatchRequestId, setDispatchRequestId] = useState('');
  const [dispatchTeamId, setDispatchTeamId] = useState('');
  const [dispatchPriority, setDispatchPriority] = useState<UrgencyLevel>('HIGH');
  const [dispatching, setDispatching] = useState(false);

  const [missionDrafts, setMissionDrafts] = useState<Record<number, MissionDraft>>({});
  const [updatingMissionId, setUpdatingMissionId] = useState<number | null>(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const parsedTeamFilter = missionTeamFilter ? Number(missionTeamFilter) : undefined;
      const [filteredTeams, unfilteredTeams, pendingList, missionList] = await Promise.all([
        rescueApi.listTeams(teamStatusFilter || undefined),
        teamStatusFilter ? rescueApi.listTeams() : Promise.resolve(null),
        distressApi.listPending(),
        rescueApi.listMissions({
          status: missionStatusFilter || undefined,
          teamId: parsedTeamFilter,
        }),
      ]);

      const completeTeams = unfilteredTeams ?? filteredTeams;
      setTeams(filteredTeams);
      setAllTeams(completeTeams);
      setPendingDistress(pendingList);
      setMissions(missionList);

      const nextTeamDrafts: Record<number, RescueTeamStatus> = {};
      for (const team of filteredTeams) {
        nextTeamDrafts[team.id] = team.status;
      }
      setTeamStatusDrafts(nextTeamDrafts);

      const nextMissionDrafts: Record<number, MissionDraft> = {};
      for (const mission of missionList) {
        nextMissionDrafts[mission.id] = {
          status: getNextMissionStatus(mission.status),
          rescuedCount: String(mission.rescuedCount),
          fieldNotes: mission.fieldNotes ?? '',
        };
      }
      setMissionDrafts(nextMissionDrafts);

      const firstAvailable = completeTeams.find((t) => t.status === 'AVAILABLE');
      setDispatchTeamId((prev) => {
        if (prev && completeTeams.some((t) => String(t.id) === prev && t.status === 'AVAILABLE')) {
          return prev;
        }
        return firstAvailable ? String(firstAvailable.id) : '';
      });

      setDispatchRequestId((prev) => {
        if (prev && pendingList.some((d) => String(d.id) === prev)) {
          return prev;
        }
        return pendingList[0] ? String(pendingList[0].id) : '';
      });
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, [teamStatusFilter, missionStatusFilter, missionTeamFilter]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const availableTeams = useMemo(
    () => allTeams.filter((t) => t.status === 'AVAILABLE'),
    [allTeams],
  );

  const selectedPendingDistress = useMemo(
    () => pendingDistress.find((d) => String(d.id) === dispatchRequestId) ?? null,
    [pendingDistress, dispatchRequestId],
  );

  useEffect(() => {
    if (selectedPendingDistress) {
      setDispatchPriority(selectedPendingDistress.urgency);
    }
  }, [selectedPendingDistress?.id]);

  const stats = useMemo(() => {
    const availableCount = allTeams.filter((t) => t.status === 'AVAILABLE').length;
    const deployedCount = allTeams.filter((t) => t.status === 'DEPLOYED').length;
    const activeMissions = missions.filter((m) => m.status !== 'COMPLETED').length;
    const immediatePending = pendingDistress.filter((d) => d.flaggedImmediate).length;
    return {
      totalTeams: allTeams.length,
      availableCount,
      deployedCount,
      activeMissions,
      pendingCount: pendingDistress.length,
      immediatePending,
    };
  }, [allTeams, missions, pendingDistress]);

  async function handleCreateTeam(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setNotice(null);

    const parsedMembers = Number(memberCount);
    if (!Number.isInteger(parsedMembers) || parsedMembers < 1 || parsedMembers > 10000) {
      setError('Member count must be a whole number between 1 and 10,000.');
      return;
    }

    let parsedLeadId: number | null = null;
    if (leadUserId.trim().length > 0) {
      const candidate = Number(leadUserId.trim());
      if (!Number.isInteger(candidate) || candidate <= 0) {
        setError('Lead user ID must be a positive number, or leave it blank.');
        return;
      }
      parsedLeadId = candidate;
    }

    setSubmittingTeam(true);
    try {
      const created = await rescueApi.createTeam({
        name: teamName.trim(),
        specialization: specialization.trim(),
        baseZone: baseZone.trim(),
        memberCount: parsedMembers,
        leadUserId: parsedLeadId,
      });
      setNotice(`Registered rescue team "${created.name}" (${created.baseZone}).`);
      setTeamName('');
      setSpecialization('');
      setBaseZone('');
      setMemberCount('8');
      setLeadUserId('');
      await loadData();
    } catch (err) {
      setError(err);
    } finally {
      setSubmittingTeam(false);
    }
  }

  async function handleUpdateTeamStatus(team: RescueTeamResponse) {
    const targetStatus = teamStatusDrafts[team.id] ?? team.status;
    if (targetStatus === team.status) {
      return;
    }
    setError(null);
    setNotice(null);
    setUpdatingTeamId(team.id);
    try {
      const updated = await rescueApi.updateTeamStatus(team.id, { status: targetStatus });
      setNotice(`Updated "${updated.name}" to ${formatEnumLabel(updated.status)}.`);
      await loadData();
    } catch (err) {
      setError(err);
    } finally {
      setUpdatingTeamId(null);
    }
  }

  function handleSelectDistressForDispatch(distress: DistressResponse) {
    setDispatchRequestId(String(distress.id));
    setDispatchPriority(distress.urgency);
  }

  async function handleDispatch(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setNotice(null);

    if (!dispatchRequestId || !dispatchTeamId) {
      setError('Select both a pending distress request and an available team.');
      return;
    }

    setDispatching(true);
    try {
      const mission = await rescueApi.dispatch({
        requestId: Number(dispatchRequestId),
        teamId: Number(dispatchTeamId),
        priority: dispatchPriority,
      });
      setNotice(
        `Dispatched "${mission.rescueTeamName}" to request #${mission.distressRequestId} (${mission.distressLocation}) — Mission #${mission.id}.`,
      );
      await loadData();
    } catch (err) {
      setError(err);
    } finally {
      setDispatching(false);
    }
  }

  function updateMissionDraft(missionId: number, patch: Partial<MissionDraft>) {
    setMissionDrafts((prev) => {
      const existing = prev[missionId] ?? {
        status: 'EN_ROUTE',
        rescuedCount: '0',
        fieldNotes: '',
      };
      return {
        ...prev,
        [missionId]: {
          ...existing,
          ...patch,
        },
      };
    });
  }

  async function handleAdvanceMission(mission: RescueMissionResponse) {
    const draft = missionDrafts[mission.id];
    if (!draft) {
      return;
    }

    setError(null);
    setNotice(null);

    const parsedRescued = Number(draft.rescuedCount);
    if (!Number.isInteger(parsedRescued) || parsedRescued < 0 || parsedRescued > 10000) {
      setError('Rescued count must be a whole number between 0 and 10,000.');
      return;
    }

    setUpdatingMissionId(mission.id);
    try {
      const updated = await rescueApi.updateMissionStatus(mission.id, {
        status: draft.status,
        rescuedCount: parsedRescued,
        fieldNotes: draft.fieldNotes.trim() || null,
      });
      setNotice(
        `Mission #${updated.id} (${updated.rescueTeamName}) updated to ${formatEnumLabel(updated.status)}.`,
      );
      await loadData();
    } catch (err) {
      setError(err);
    } finally {
      setUpdatingMissionId(null);
    }
  }

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div>
          <h2 className="page-title">Rescue Teams &amp; Dispatch</h2>
          <p className="page-subtitle">
            Assign available squads to pending distress calls and update mission status in the field.
          </p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => void loadData()}
            disabled={loading}
          >
            <RefreshCw size={14} className={loading ? 'spin' : ''} aria-hidden="true" />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      {error ? <ErrorBanner error={error} onDismiss={() => setError(null)} /> : null}

      {notice && (
        <div className="alert-banner alert-success" role="status">
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
            <CheckCircle2 size={16} aria-hidden="true" />
            <span>{notice}</span>
          </span>
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            onClick={() => setNotice(null)}
          >
            Dismiss
          </button>
        </div>
      )}

      <div className="stats-grid">
        <div className="stat-tile stat-tile-info">
          <span className="stat-label">Registered teams</span>
          <span className="stat-value">{stats.totalTeams}</span>
          <span className="stat-meta">{stats.availableCount} ready to deploy</span>
        </div>
        <div className="stat-tile stat-tile-info">
          <span className="stat-label">Deployed units</span>
          <span className="stat-value">{stats.deployedCount}</span>
          <span className="stat-meta">{stats.activeMissions} active missions</span>
        </div>
        <div className={`stat-tile ${stats.immediatePending > 0 ? 'stat-tile-danger' : 'stat-tile-info'}`}>
          <span className="stat-label">Pending distress calls</span>
          <span className="stat-value">{stats.pendingCount}</span>
          <span className="stat-meta">{stats.immediatePending} marked immediate</span>
        </div>
      </div>

      {isAuthority && (
        <div className="grid-2">
          <section className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">Dispatch a Rescue Team</h3>
                <p className="card-subtitle">
                  Assign an available squad to a waiting distress call.
                </p>
              </div>
            </div>
            <div className="card-body">
              <form className="form-grid" onSubmit={(e) => void handleDispatch(e)}>
                <div className="form-group">
                  <label className="form-label" htmlFor="dispatch-request">
                    Pending distress request
                  </label>
                  <select
                    id="dispatch-request"
                    className="form-select"
                    value={dispatchRequestId}
                    onChange={(e) => {
                      const val = e.target.value;
                      setDispatchRequestId(val);
                      const chosen = pendingDistress.find((d) => String(d.id) === val);
                      if (chosen) {
                        setDispatchPriority(chosen.urgency);
                      }
                    }}
                    required
                  >
                    <option value="">
                      {pendingDistress.length === 0
                        ? 'No pending requests'
                        : 'Select a pending request...'}
                    </option>
                    {pendingDistress.map((req) => (
                      <option key={req.id} value={req.id}>
                        #{req.id} — {req.callerName} ({req.location}) [{formatEnumLabel(req.urgency)}]
                        {req.flaggedImmediate ? ' — Immediate' : ''}
                      </option>
                    ))}
                  </select>
                </div>

                {selectedPendingDistress && (
                  <div
                    className={`alert-banner ${
                      selectedPendingDistress.flaggedImmediate ? 'alert-danger' : 'alert-info'
                    }`}
                  >
                    <div className="stack-md" style={{ gap: 6 }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                        <strong>
                          #{selectedPendingDistress.id}: {selectedPendingDistress.callerName}
                        </strong>
                        <StatusBadge value={selectedPendingDistress.urgency} size="sm" />
                        {selectedPendingDistress.flaggedImmediate && (
                          <StatusBadge value="IMMEDIATE" label="Immediate" size="sm" />
                        )}
                      </div>
                      <span>
                        <strong>Location:</strong> {selectedPendingDistress.location}
                        {selectedPendingDistress.contactPhone
                          ? ` · ${selectedPendingDistress.contactPhone}`
                          : ''}
                      </span>
                      <span>{selectedPendingDistress.description}</span>
                    </div>
                  </div>
                )}

                <div className="form-row">
                  <div className="form-group">
                    <label className="form-label" htmlFor="dispatch-team">
                      Available squad
                    </label>
                    <select
                      id="dispatch-team"
                      className="form-select"
                      value={dispatchTeamId}
                      onChange={(e) => setDispatchTeamId(e.target.value)}
                      required
                    >
                      <option value="">
                        {availableTeams.length === 0
                          ? 'No available squads'
                          : 'Select an available squad...'}
                      </option>
                      {availableTeams.map((team) => (
                        <option key={team.id} value={team.id}>
                          #{team.id} — {team.name} ({team.baseZone}, {team.memberCount} members)
                        </option>
                      ))}
                    </select>
                  </div>

                  <div className="form-group">
                    <label className="form-label" htmlFor="dispatch-priority">
                      Priority
                    </label>
                    <select
                      id="dispatch-priority"
                      className="form-select"
                      value={dispatchPriority}
                      onChange={(e) => setDispatchPriority(e.target.value as UrgencyLevel)}
                    >
                      {URGENCY_LEVELS.map((level) => (
                        <option key={level} value={level}>
                          {formatEnumLabel(level)}
                        </option>
                      ))}
                    </select>
                  </div>
                </div>

                <div>
                  <button
                    type="submit"
                    className="btn btn-danger"
                    disabled={dispatching || !dispatchRequestId || !dispatchTeamId}
                  >
                    <Send size={15} aria-hidden="true" />
                    <span>{dispatching ? 'Dispatching...' : 'Dispatch team'}</span>
                  </button>
                </div>
              </form>
            </div>
          </section>

          <section className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">Register New Rescue Team</h3>
                <p className="card-subtitle">
                  Add a field squad to the active dispatch roster.
                </p>
              </div>
            </div>
            <div className="card-body">
              <form className="form-grid" onSubmit={(e) => void handleCreateTeam(e)}>
                <div className="form-row">
                  <div className="form-group">
                    <label className="form-label" htmlFor="team-name">
                      Team name
                    </label>
                    <input
                      id="team-name"
                      type="text"
                      className="form-control"
                      value={teamName}
                      onChange={(e) => setTeamName(e.target.value)}
                      maxLength={120}
                      placeholder="Coastal Swift Delta"
                      required
                    />
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="team-spec">
                      Specialization
                    </label>
                    <input
                      id="team-spec"
                      type="text"
                      className="form-control"
                      value={specialization}
                      onChange={(e) => setSpecialization(e.target.value)}
                      maxLength={120}
                      placeholder="Marine & flood evacuation"
                      required
                    />
                  </div>
                </div>

                <div className="form-row">
                  <div className="form-group">
                    <label className="form-label" htmlFor="team-zone">
                      Base zone
                    </label>
                    <input
                      id="team-zone"
                      type="text"
                      className="form-control"
                      value={baseZone}
                      onChange={(e) => setBaseZone(e.target.value)}
                      maxLength={150}
                      placeholder="East Coast - Bay of Bengal"
                      required
                    />
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="team-members">
                      Members
                    </label>
                    <input
                      id="team-members"
                      type="number"
                      className="form-control"
                      min={1}
                      max={10000}
                      value={memberCount}
                      onChange={(e) => setMemberCount(e.target.value)}
                      required
                    />
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="team-lead-id">
                      Lead account ID (optional)
                    </label>
                    <input
                      id="team-lead-id"
                      type="number"
                      className="form-control"
                      min={1}
                      value={leadUserId}
                      onChange={(e) => setLeadUserId(e.target.value)}
                      placeholder="User ID"
                    />
                  </div>
                </div>

                <div>
                  <button type="submit" className="btn btn-primary" disabled={submittingTeam}>
                    <Plus size={15} aria-hidden="true" />
                    <span>{submittingTeam ? 'Registering...' : 'Register team'}</span>
                  </button>
                </div>
              </form>
            </div>
          </section>
        </div>
      )}

      <section className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">Pending Distress Queue</h3>
            <p className="card-subtitle">
              Waiting requests sorted by immediate priority and urgency.
            </p>
          </div>
          <span className="form-hint tabular-nums">{pendingDistress.length} waiting</span>
        </div>
        <div className="table-container">
          {pendingDistress.length === 0 ? (
            <div className="empty-state">No pending distress requests awaiting dispatch.</div>
          ) : (
            <table className="data-table">
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Caller</th>
                  <th>Location</th>
                  <th>Priority</th>
                  <th>Details</th>
                  <th>Submitted</th>
                  {isAuthority && <th>Select</th>}
                </tr>
              </thead>
              <tbody>
                {pendingDistress.map((req) => (
                  <tr key={req.id} className={req.flaggedImmediate ? 'row-urgent' : undefined}>
                    <td>#{req.id}</td>
                    <td>
                      <strong>{req.callerName}</strong>
                      {req.contactPhone && <div className="form-hint">{req.contactPhone}</div>}
                    </td>
                    <td>{req.location}</td>
                    <td>
                      <div className="table-actions">
                        <StatusBadge value={req.urgency} size="sm" />
                        {req.flaggedImmediate && (
                          <StatusBadge value="IMMEDIATE" label="Immediate" size="sm" />
                        )}
                      </div>
                    </td>
                    <td>{req.description}</td>
                    <td>{formatDateTime(req.createdAt)}</td>
                    {isAuthority && (
                      <td>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => handleSelectDistressForDispatch(req)}
                        >
                          Select
                        </button>
                      </td>
                    )}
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
              <Users size={16} style={{ verticalAlign: 'text-bottom', marginRight: 6 }} />
              Rescue Teams
            </h3>
            <p className="card-subtitle">
              Deployed squads remain active until their current mission is completed.
            </p>
          </div>
          <div className="filter-bar">
            <div className="form-group">
              <label className="form-label" htmlFor="team-status-filter">
                Status
              </label>
              <select
                id="team-status-filter"
                className="form-select"
                value={teamStatusFilter}
                onChange={(e) => setTeamStatusFilter(e.target.value as RescueTeamStatus | '')}
              >
                <option value="">All statuses</option>
                {RESCUE_TEAM_STATUSES.map((status) => (
                  <option key={status} value={status}>
                    {formatEnumLabel(status)}
                  </option>
                ))}
              </select>
            </div>
          </div>
        </div>

        <div className="table-container">
          {loading && teams.length === 0 ? (
            <div className="loading-panel">
              <div className="spinner" aria-hidden="true" />
              <span>Loading rescue teams...</span>
            </div>
          ) : teams.length === 0 ? (
            <div className="empty-state">No rescue teams match the selected status filter.</div>
          ) : (
            <table className="data-table">
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Team</th>
                  <th>Base zone</th>
                  <th>Size</th>
                  <th>Team lead</th>
                  <th>Status</th>
                  {canUpdateStatuses && <th>Change status</th>}
                </tr>
              </thead>
              <tbody>
                {teams.map((team) => {
                  const draftStatus = teamStatusDrafts[team.id] ?? team.status;
                  return (
                    <tr key={team.id}>
                      <td>#{team.id}</td>
                      <td>
                        <strong>{team.name}</strong>
                        <div className="form-hint">{team.specialization}</div>
                      </td>
                      <td>{team.baseZone}</td>
                      <td>{team.memberCount} members</td>
                      <td>
                        {team.leadEmail ? (
                          <span>
                            {team.leadEmail}{' '}
                            {team.leadUserId ? <span className="form-hint">(#{team.leadUserId})</span> : null}
                          </span>
                        ) : (
                          <span className="form-hint">Unassigned</span>
                        )}
                      </td>
                      <td>
                        <StatusBadge value={team.status} size="sm" />
                      </td>
                      {canUpdateStatuses && (
                        <td>
                          <div className="table-actions">
                            <select
                              className="form-select"
                              style={{ width: 'auto', minWidth: 124 }}
                              aria-label={`Status for ${team.name}`}
                              value={draftStatus}
                              onChange={(e) =>
                                setTeamStatusDrafts((prev) => ({
                                  ...prev,
                                  [team.id]: e.target.value as RescueTeamStatus,
                                }))
                              }
                            >
                              {RESCUE_TEAM_STATUSES.map((st) => (
                                <option key={st} value={st}>
                                  {formatEnumLabel(st)}
                                </option>
                              ))}
                            </select>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              disabled={draftStatus === team.status || updatingTeamId === team.id}
                              onClick={() => void handleUpdateTeamStatus(team)}
                            >
                              {updatingTeamId === team.id ? 'Saving...' : 'Update'}
                            </button>
                          </div>
                        </td>
                      )}
                    </tr>
                  );
                })}
              </tbody>
            </table>
          )}
        </div>
      </section>

      <section className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">
              <Truck size={16} style={{ verticalAlign: 'text-bottom', marginRight: 6 }} />
              Active &amp; Completed Missions
            </h3>
            <p className="card-subtitle">
              Advance field stage, log people rescued, and add operational notes.
            </p>
          </div>
          <div className="filter-bar">
            <div className="form-group">
              <label className="form-label" htmlFor="mission-status-filter">
                Stage
              </label>
              <select
                id="mission-status-filter"
                className="form-select"
                value={missionStatusFilter}
                onChange={(e) => setMissionStatusFilter(e.target.value as MissionStatus | '')}
              >
                <option value="">All stages</option>
                {MISSION_STATUSES.map((st) => (
                  <option key={st} value={st}>
                    {formatEnumLabel(st)}
                  </option>
                ))}
              </select>
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="mission-team-filter">
                Team
              </label>
              <select
                id="mission-team-filter"
                className="form-select"
                value={missionTeamFilter}
                onChange={(e) => setMissionTeamFilter(e.target.value)}
              >
                <option value="">All teams</option>
                {allTeams.map((team) => (
                  <option key={team.id} value={team.id}>
                    {team.name}
                  </option>
                ))}
              </select>
            </div>
          </div>
        </div>

        <div className="table-container">
          {missions.length === 0 ? (
            <div className="empty-state">
              {loading ? 'Loading missions...' : 'No missions found for the selected filters.'}
            </div>
          ) : (
            <table className="data-table">
              <thead>
                <tr>
                  <th>Mission</th>
                  <th>Caller &amp; location</th>
                  <th>Squad</th>
                  <th>Priority &amp; stage</th>
                  <th>Rescued &amp; notes</th>
                  <th>Timeline</th>
                  {canUpdateStatuses && <th>Update stage</th>}
                </tr>
              </thead>
              <tbody>
                {missions.map((mission) => {
                  const draft = missionDrafts[mission.id] ?? {
                    status: getNextMissionStatus(mission.status),
                    rescuedCount: String(mission.rescuedCount),
                    fieldNotes: mission.fieldNotes ?? '',
                  };
                  const forwardOptions = getForwardMissionStatuses(mission.status);
                  const isCompleted = mission.status === 'COMPLETED';
                  const isCritical = mission.priority === 'CRITICAL' && !isCompleted;

                  return (
                    <tr key={mission.id} className={isCritical ? 'row-urgent' : undefined}>
                      <td>
                        <strong>#{mission.id}</strong>
                        {mission.dispatchedByEmail && (
                          <div className="form-hint">By {mission.dispatchedByEmail}</div>
                        )}
                      </td>
                      <td>
                        <strong>
                          #{mission.distressRequestId} · {mission.callerName}
                        </strong>
                        <div className="form-hint">{mission.distressLocation}</div>
                      </td>
                      <td>{mission.rescueTeamName}</td>
                      <td>
                        <div className="table-actions">
                          <StatusBadge value={mission.priority} size="sm" />
                          <StatusBadge value={mission.status} size="sm" />
                        </div>
                      </td>
                      <td>
                        <div>
                          <strong>{mission.rescuedCount}</strong> rescued
                        </div>
                        <div className="form-hint">
                          {mission.fieldNotes || 'No notes yet'}
                        </div>
                      </td>
                      <td>
                        <div className="form-hint">Assigned: {formatDateTime(mission.assignedAt)}</div>
                        {mission.completedAt && (
                          <div className="form-hint">
                            Done: {formatDateTime(mission.completedAt)}
                          </div>
                        )}
                      </td>
                      {canUpdateStatuses && (
                        <td style={{ minWidth: 280 }}>
                          {isCompleted ? (
                            <span className="form-hint">
                              Completed; squad available for dispatch.
                            </span>
                          ) : (
                            <div className="form-grid" style={{ gap: 8 }}>
                              <div className="form-row" style={{ gridTemplateColumns: '1fr 90px', gap: 8 }}>
                                <select
                                  className="form-select"
                                  aria-label={`Next stage for mission ${mission.id}`}
                                  value={draft.status}
                                  onChange={(e) =>
                                    updateMissionDraft(mission.id, {
                                      status: e.target.value as MissionStatus,
                                    })
                                  }
                                >
                                  {forwardOptions.map((st) => (
                                    <option key={st} value={st}>
                                      {formatEnumLabel(st)}
                                    </option>
                                  ))}
                                </select>
                                <input
                                  type="number"
                                  className="form-control"
                                  min={0}
                                  max={10000}
                                  aria-label={`Rescued count for mission ${mission.id}`}
                                  title="Rescued count"
                                  value={draft.rescuedCount}
                                  onChange={(e) =>
                                    updateMissionDraft(mission.id, { rescuedCount: e.target.value })
                                  }
                                />
                              </div>
                              <div style={{ display: 'flex', gap: 8 }}>
                                <input
                                  type="text"
                                  className="form-control"
                                  maxLength={1500}
                                  placeholder="Field notes (optional)"
                                  aria-label={`Field notes for mission ${mission.id}`}
                                  value={draft.fieldNotes}
                                  onChange={(e) =>
                                    updateMissionDraft(mission.id, { fieldNotes: e.target.value })
                                  }
                                />
                                <button
                                  type="button"
                                  className={`btn btn-sm ${
                                    draft.status === 'COMPLETED' ? 'btn-success' : 'btn-primary'
                                  }`}
                                  disabled={updatingMissionId === mission.id}
                                  onClick={() => void handleAdvanceMission(mission)}
                                >
                                  <ArrowRight size={14} aria-hidden="true" />
                                  <span>
                                    {updatingMissionId === mission.id
                                      ? 'Saving...'
                                      : draft.status === 'COMPLETED'
                                        ? 'Complete'
                                        : 'Save'}
                                  </span>
                                </button>
                              </div>
                            </div>
                          )}
                        </td>
                      )}
                    </tr>
                  );
                })}
              </tbody>
            </table>
          )}
        </div>
      </section>
    </div>
  );
}

export default RescuePage;
