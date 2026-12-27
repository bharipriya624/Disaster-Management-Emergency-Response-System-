import { useCallback, useEffect, useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import {
  Building2,
  CheckCircle2,
  HeartPulse,
  LogOut,
  MapPin,
  Plus,
  RefreshCw,
  UserCheck,
} from 'lucide-react';
import { shelterApi } from '../api/endpoints';
import { ErrorBanner } from '../components/ErrorBanner';
import { StatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import {
  SHELTER_STATUSES,
  TREATMENT_STATUSES,
  URGENCY_LEVELS,
} from '../types/api';
import type {
  EvacueeResponse,
  ShelterResponse,
  ShelterStatus,
  TreatmentStatus,
  UrgencyLevel,
} from '../types/api';
import { formatDateTime, formatEnumLabel } from '../utils/format';

interface EvacueeTriageDraft {
  treatmentStatus: TreatmentStatus;
  assignedMedicalNote: string;
}

function getCapacityBarClass(shelter: ShelterResponse): string {
  if (shelter.occupancyPercent >= 100 || shelter.status === 'FULL' || shelter.status === 'CLOSED') {
    return 'progress-danger';
  }
  if (shelter.nearCapacityWarning || shelter.occupancyPercent >= 85) {
    return 'progress-warning';
  }
  return 'progress-ok';
}

export function SheltersPage() {
  const { hasRole } = useAuth();
  const canManageShelters = hasRole('AUTHORITY', 'COORDINATOR');

  const [shelters, setShelters] = useState<ShelterResponse[]>([]);
  const [statusFilter, setStatusFilter] = useState<ShelterStatus | ''>('');
  const [locationInput, setLocationInput] = useState('');
  const [appliedLocation, setAppliedLocation] = useState('');

  const [selectedShelterId, setSelectedShelterId] = useState<number | null>(null);
  const [evacuees, setEvacuees] = useState<EvacueeResponse[]>([]);
  const [loadingEvacuees, setLoadingEvacuees] = useState(false);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [shelterStatusDrafts, setShelterStatusDrafts] = useState<Record<number, ShelterStatus>>({});
  const [updatingShelterId, setUpdatingShelterId] = useState<number | null>(null);

  const [shelterName, setShelterName] = useState('');
  const [shelterLocation, setShelterLocation] = useState('');
  const [shelterMaxCap, setShelterMaxCap] = useState('250');
  const [shelterContact, setShelterContact] = useState('');
  const [shelterStatus, setShelterStatus] = useState<ShelterStatus>('OPEN');
  const [creatingShelter, setCreatingShelter] = useState(false);

  const [fullName, setFullName] = useState('');
  const [age, setAge] = useState('30');
  const [familyGroup, setFamilyGroup] = useState('');
  const [medicalNeed, setMedicalNeed] = useState('');
  const [urgency, setUrgency] = useState<UrgencyLevel>('MEDIUM');
  const [registeringEvacuee, setRegisteringEvacuee] = useState(false);

  const [triageDrafts, setTriageDrafts] = useState<Record<number, EvacueeTriageDraft>>({});
  const [savingEvacueeId, setSavingEvacueeId] = useState<number | null>(null);

  const loadShelters = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const list = await shelterApi.list({
        status: statusFilter || undefined,
        location: appliedLocation || undefined,
      });
      setShelters(list);

      const nextDrafts: Record<number, ShelterStatus> = {};
      for (const shelter of list) {
        nextDrafts[shelter.id] = shelter.status;
      }
      setShelterStatusDrafts(nextDrafts);

      if (canManageShelters) {
        setSelectedShelterId((prev) => {
          if (prev !== null && list.some((s) => s.id === prev)) {
            return prev;
          }
          return list[0] ? list[0].id : null;
        });
      }
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, [statusFilter, appliedLocation, canManageShelters]);

  const loadEvacueesForShelter = useCallback(
    async (shelterId: number | null) => {
      if (!canManageShelters || shelterId === null) {
        setEvacuees([]);
        return;
      }
      setLoadingEvacuees(true);
      try {
        const list = await shelterApi.listEvacueesByShelter(shelterId);
        setEvacuees(list);
        const nextTriage: Record<number, EvacueeTriageDraft> = {};
        for (const ev of list) {
          nextTriage[ev.id] = {
            treatmentStatus: ev.treatmentStatus,
            assignedMedicalNote: ev.assignedMedicalNote ?? '',
          };
        }
        setTriageDrafts(nextTriage);
      } catch (err) {
        setError(err);
      } finally {
        setLoadingEvacuees(false);
      }
    },
    [canManageShelters],
  );

  useEffect(() => {
    void loadShelters();
  }, [loadShelters]);

  useEffect(() => {
    void loadEvacueesForShelter(selectedShelterId);
  }, [selectedShelterId, loadEvacueesForShelter]);

  const selectedShelter = useMemo(
    () => shelters.find((s) => s.id === selectedShelterId) ?? null,
    [shelters, selectedShelterId],
  );

  const stats = useMemo(() => {
    const totalCap = shelters.reduce((sum, s) => sum + s.maxCapacity, 0);
    const totalOcc = shelters.reduce((sum, s) => sum + s.currentOccupancy, 0);
    const nearOrFull = shelters.filter(
      (s) => s.nearCapacityWarning || s.occupancyPercent >= 85 || s.status === 'FULL',
    ).length;
    return {
      count: shelters.length,
      totalCap,
      totalOcc,
      availableSpots: Math.max(0, totalCap - totalOcc),
      nearOrFull,
    };
  }, [shelters]);

  function handleLocationFilterSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setAppliedLocation(locationInput.trim());
  }

  async function handleCreateShelter(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setNotice(null);

    const parsedCap = Number(shelterMaxCap);
    if (!Number.isInteger(parsedCap) || parsedCap < 1 || parsedCap > 1000000) {
      setError('Max capacity must be a whole number between 1 and 1,000,000.');
      return;
    }

    setCreatingShelter(true);
    try {
      const created = await shelterApi.create({
        name: shelterName.trim(),
        location: shelterLocation.trim(),
        maxCapacity: parsedCap,
        contactPerson: shelterContact.trim(),
        status: shelterStatus,
      });
      setNotice(`Opened shelter "${created.name}" (${created.maxCapacity} beds).`);
      setShelterName('');
      setShelterLocation('');
      setShelterMaxCap('250');
      setShelterContact('');
      setShelterStatus('OPEN');
      setSelectedShelterId(created.id);
      await loadShelters();
    } catch (err) {
      setError(err);
    } finally {
      setCreatingShelter(false);
    }
  }

  async function handleUpdateShelterStatus(shelter: ShelterResponse) {
    const targetStatus = shelterStatusDrafts[shelter.id] ?? shelter.status;
    if (targetStatus === shelter.status) {
      return;
    }
    setError(null);
    setNotice(null);
    setUpdatingShelterId(shelter.id);
    try {
      const updated = await shelterApi.updateStatus(shelter.id, { status: targetStatus });
      setNotice(`Updated "${updated.name}" status to ${formatEnumLabel(updated.status)}.`);
      await loadShelters();
    } catch (err) {
      setError(err);
    } finally {
      setUpdatingShelterId(null);
    }
  }

  async function handleRegisterEvacuee(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (selectedShelterId === null) {
      setError('Select a shelter before checking in an evacuee.');
      return;
    }

    setError(null);
    setNotice(null);

    const parsedAge = Number(age);
    if (!Number.isInteger(parsedAge) || parsedAge < 0 || parsedAge > 120) {
      setError('Age must be a whole number between 0 and 120.');
      return;
    }

    setRegisteringEvacuee(true);
    try {
      const created = await shelterApi.registerEvacuee(selectedShelterId, {
        fullName: fullName.trim(),
        age: parsedAge,
        familyGroup: familyGroup.trim() || null,
        medicalNeed: medicalNeed.trim() || null,
        urgency,
      });
      setNotice(`Checked in ${created.fullName} at "${created.shelterName}".`);
      setFullName('');
      setAge('30');
      setFamilyGroup('');
      setMedicalNeed('');
      setUrgency('MEDIUM');
      await Promise.all([loadShelters(), loadEvacueesForShelter(selectedShelterId)]);
    } catch (err) {
      setError(err);
    } finally {
      setRegisteringEvacuee(false);
    }
  }

  function updateTriageDraft(evacueeId: number, patch: Partial<EvacueeTriageDraft>) {
    setTriageDrafts((prev) => {
      const current = prev[evacueeId] ?? {
        treatmentStatus: 'WAITING',
        assignedMedicalNote: '',
      };
      return {
        ...prev,
        [evacueeId]: {
          ...current,
          ...patch,
        },
      };
    });
  }

  async function handleSaveTriage(evacuee: EvacueeResponse) {
    const draft = triageDrafts[evacuee.id];
    if (!draft) {
      return;
    }
    setError(null);
    setNotice(null);
    setSavingEvacueeId(evacuee.id);
    try {
      const updated = await shelterApi.updateEvacueeTreatment(evacuee.id, {
        treatmentStatus: draft.treatmentStatus,
        assignedMedicalNote: draft.assignedMedicalNote.trim() || null,
      });
      setNotice(
        `Saved triage status (${formatEnumLabel(updated.treatmentStatus)}) for ${updated.fullName}.`,
      );
      await Promise.all([loadShelters(), loadEvacueesForShelter(selectedShelterId)]);
    } catch (err) {
      setError(err);
    } finally {
      setSavingEvacueeId(null);
    }
  }

  async function handleCheckout(evacuee: EvacueeResponse) {
    setError(null);
    setNotice(null);
    setSavingEvacueeId(evacuee.id);
    try {
      const updated = await shelterApi.checkoutEvacuee(evacuee.id);
      setNotice(
        `Checked out ${updated.fullName} from "${updated.shelterName}" and freed 1 bed.`,
      );
      await Promise.all([loadShelters(), loadEvacueesForShelter(selectedShelterId)]);
    } catch (err) {
      setError(err);
    } finally {
      setSavingEvacueeId(null);
    }
  }

  const selectedShelterBlocked =
    selectedShelter !== null &&
    (selectedShelter.status === 'CLOSED' ||
      selectedShelter.status === 'FULL' ||
      selectedShelter.currentOccupancy >= selectedShelter.maxCapacity);

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div>
          <h2 className="page-title">Shelters &amp; Evacuees</h2>
          <p className="page-subtitle">
            View open relief camps, monitor 85% capacity alerts, and manage evacuee check-in and
            medical triage.
          </p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => {
              void loadShelters();
              if (canManageShelters && selectedShelterId !== null) {
                void loadEvacueesForShelter(selectedShelterId);
              }
            }}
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
          <span className="stat-label">Listed shelters</span>
          <span className="stat-value">{stats.count}</span>
          <span className="stat-meta">{stats.totalCap.toLocaleString()} total beds</span>
        </div>
        <div className="stat-tile stat-tile-success">
          <span className="stat-label">Available spots</span>
          <span className="stat-value">{stats.availableSpots.toLocaleString()}</span>
          <span className="stat-meta">{stats.totalOcc.toLocaleString()} occupied</span>
        </div>
        <div className={`stat-tile ${stats.nearOrFull > 0 ? 'stat-tile-warning' : 'stat-tile-info'}`}>
          <span className="stat-label">Near capacity / full</span>
          <span className="stat-value">{stats.nearOrFull}</span>
          <span className="stat-meta">&ge;85% occupied or marked full</span>
        </div>
      </div>

      {canManageShelters && (
        <section className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Add Relief Shelter</h3>
              <p className="card-subtitle">
                Register a shelter camp and set its bed capacity.
              </p>
            </div>
          </div>
          <div className="card-body">
            <form className="form-grid" onSubmit={(e) => void handleCreateShelter(e)}>
              <div className="form-row">
                <div className="form-group">
                  <label className="form-label" htmlFor="shelter-name">
                    Shelter name
                  </label>
                  <input
                    id="shelter-name"
                    type="text"
                    className="form-control"
                    maxLength={180}
                    value={shelterName}
                    onChange={(e) => setShelterName(e.target.value)}
                    placeholder="Coastal Community Relief Center"
                    required
                  />
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="shelter-location">
                    Location or zone
                  </label>
                  <input
                    id="shelter-location"
                    type="text"
                    className="form-control"
                    maxLength={180}
                    value={shelterLocation}
                    onChange={(e) => setShelterLocation(e.target.value)}
                    placeholder="Ward 14 - East Coast"
                    required
                  />
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="shelter-contact">
                    Coordinator / contact
                  </label>
                  <input
                    id="shelter-contact"
                    type="text"
                    className="form-control"
                    maxLength={120}
                    value={shelterContact}
                    onChange={(e) => setShelterContact(e.target.value)}
                    placeholder="Dr. Mehta"
                    required
                  />
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="shelter-cap">
                    Bed capacity
                  </label>
                  <input
                    id="shelter-cap"
                    type="number"
                    className="form-control"
                    min={1}
                    max={1000000}
                    value={shelterMaxCap}
                    onChange={(e) => setShelterMaxCap(e.target.value)}
                    required
                  />
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="shelter-init-status">
                    Initial status
                  </label>
                  <select
                    id="shelter-init-status"
                    className="form-select"
                    value={shelterStatus}
                    onChange={(e) => setShelterStatus(e.target.value as ShelterStatus)}
                  >
                    {SHELTER_STATUSES.map((st) => (
                      <option key={st} value={st}>
                        {formatEnumLabel(st)}
                      </option>
                    ))}
                  </select>
                </div>
              </div>
              <div>
                <button type="submit" className="btn btn-primary" disabled={creatingShelter}>
                  <Plus size={15} aria-hidden="true" />
                  <span>{creatingShelter ? 'Creating...' : 'Create shelter'}</span>
                </button>
              </div>
            </form>
          </div>
        </section>
      )}

      <section className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">
              <Building2 size={16} style={{ verticalAlign: 'text-bottom', marginRight: 6 }} />
              Shelter Directory
            </h3>
            <p className="card-subtitle">
              Warnings appear at 85% occupancy; check-ins pause automatically when full or closed.
            </p>
          </div>
          <form className="filter-bar" onSubmit={handleLocationFilterSubmit}>
            <div className="form-group">
              <label className="form-label" htmlFor="shelter-status-filter">
                Status
              </label>
              <select
                id="shelter-status-filter"
                className="form-select"
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value as ShelterStatus | '')}
              >
                <option value="">All statuses</option>
                {SHELTER_STATUSES.map((st) => (
                  <option key={st} value={st}>
                    {formatEnumLabel(st)}
                  </option>
                ))}
              </select>
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="shelter-location-filter">
                Location
              </label>
              <input
                id="shelter-location-filter"
                type="text"
                className="form-control"
                value={locationInput}
                onChange={(e) => setLocationInput(e.target.value)}
                placeholder="Zone or ward..."
              />
            </div>
            <button type="submit" className="btn btn-secondary">
              <MapPin size={14} aria-hidden="true" />
              <span>Filter</span>
            </button>
            {appliedLocation && (
              <button
                type="button"
                className="btn btn-ghost"
                onClick={() => {
                  setLocationInput('');
                  setAppliedLocation('');
                }}
              >
                Clear
              </button>
            )}
          </form>
        </div>

        <div className="table-container">
          {loading && shelters.length === 0 ? (
            <div className="loading-panel">
              <div className="spinner" aria-hidden="true" />
              <span>Loading shelters...</span>
            </div>
          ) : shelters.length === 0 ? (
            <div className="empty-state">No shelters match the selected filters.</div>
          ) : (
            <table className="data-table">
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Shelter &amp; contact</th>
                  <th>Location</th>
                  <th>Status</th>
                  <th>Occupancy</th>
                  {canManageShelters && <th>Change status</th>}
                  {canManageShelters && <th>Evacuees</th>}
                </tr>
              </thead>
              <tbody>
                {shelters.map((shelter) => {
                  const isFull = shelter.occupancyPercent >= 100 || shelter.status === 'FULL';
                  const isNearCap =
                    !isFull && (shelter.nearCapacityWarning || shelter.occupancyPercent >= 85);
                  const clampedPercent = Math.max(0, Math.min(100, shelter.occupancyPercent));
                  const draftStatus = shelterStatusDrafts[shelter.id] ?? shelter.status;
                  const isSelected = shelter.id === selectedShelterId;

                  return (
                    <tr
                      key={shelter.id}
                      className={isFull || isNearCap ? 'row-urgent' : undefined}
                    >
                      <td>#{shelter.id}</td>
                      <td>
                        <strong>{shelter.name}</strong>
                        <div className="form-hint">Contact: {shelter.contactPerson}</div>
                      </td>
                      <td>{shelter.location}</td>
                      <td>
                        <StatusBadge value={shelter.status} size="sm" />
                      </td>
                      <td style={{ minWidth: 220 }}>
                        <div className="progress-wrap">
                          <div className="progress-track">
                            <div
                              className={`progress-fill ${getCapacityBarClass(shelter)}`}
                              style={{ width: `${clampedPercent}%` }}
                            />
                          </div>
                          <div className="progress-meta">
                            <span>
                              {shelter.currentOccupancy}/{shelter.maxCapacity} beds (
                              {shelter.occupancyPercent.toFixed(1)}%) · {shelter.availableSpots} free
                            </span>
                          </div>
                          {isNearCap && (
                            <div>
                              <StatusBadge
                                value="NEAR_CAPACITY"
                                label="Near capacity"
                                size="sm"
                              />
                            </div>
                          )}
                        </div>
                      </td>
                      {canManageShelters && (
                        <td>
                          <div className="table-actions">
                            <select
                              className="form-select"
                              style={{ width: 'auto', minWidth: 124 }}
                              aria-label={`Status for ${shelter.name}`}
                              value={draftStatus}
                              onChange={(e) =>
                                setShelterStatusDrafts((prev) => ({
                                  ...prev,
                                  [shelter.id]: e.target.value as ShelterStatus,
                                }))
                              }
                            >
                              {SHELTER_STATUSES.map((st) => (
                                <option key={st} value={st}>
                                  {formatEnumLabel(st)}
                                </option>
                              ))}
                            </select>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              disabled={
                                draftStatus === shelter.status || updatingShelterId === shelter.id
                              }
                              onClick={() => void handleUpdateShelterStatus(shelter)}
                            >
                              {updatingShelterId === shelter.id ? 'Saving...' : 'Update'}
                            </button>
                          </div>
                        </td>
                      )}
                      {canManageShelters && (
                        <td>
                          <button
                            type="button"
                            className={`btn btn-sm ${isSelected ? 'btn-primary' : 'btn-secondary'}`}
                            onClick={() => setSelectedShelterId(shelter.id)}
                          >
                            <UserCheck size={14} aria-hidden="true" />
                            <span>{isSelected ? 'Selected' : 'View evacuees'}</span>
                          </button>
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

      {canManageShelters && (
        <section className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">
                <HeartPulse size={16} style={{ verticalAlign: 'text-bottom', marginRight: 6 }} />
                Evacuee Check-In &amp; Medical Triage
              </h3>
              <p className="card-subtitle">
                Check in displaced residents, track medical notes, and check them out when beds
                become free.
              </p>
            </div>
            <div className="filter-bar">
              <div className="form-group">
                <label className="form-label" htmlFor="selected-shelter-select">
                  Shelter
                </label>
                <select
                  id="selected-shelter-select"
                  className="form-select"
                  value={selectedShelterId ?? ''}
                  onChange={(e) =>
                    setSelectedShelterId(e.target.value ? Number(e.target.value) : null)
                  }
                >
                  <option value="">Select a shelter...</option>
                  {shelters.map((s) => (
                    <option key={s.id} value={s.id}>
                      #{s.id} — {s.name} ({s.currentOccupancy}/{s.maxCapacity} · {formatEnumLabel(s.status)})
                    </option>
                  ))}
                </select>
              </div>
            </div>
          </div>

          <div className="card-body stack-lg">
            {!selectedShelter ? (
              <div className="empty-state">
                Select a shelter above to manage evacuees.
              </div>
            ) : (
              <>
                <div
                  className={`alert-banner ${
                    selectedShelterBlocked
                      ? 'alert-danger'
                      : selectedShelter.nearCapacityWarning
                        ? 'alert-warning'
                        : 'alert-info'
                  }`}
                >
                  <div>
                    <strong>
                      {selectedShelter.name} ({selectedShelter.location})
                    </strong>{' '}
                    — {selectedShelter.currentOccupancy}/{selectedShelter.maxCapacity} beds filled (
                    {selectedShelter.occupancyPercent.toFixed(1)}%), {selectedShelter.availableSpots}{' '}
                    available.
                    {selectedShelterBlocked &&
                      ' New check-ins are paused because this shelter is full or closed.'}
                  </div>
                  <StatusBadge value={selectedShelter.status} size="sm" />
                </div>

                <form className="form-grid" onSubmit={(e) => void handleRegisterEvacuee(e)}>
                  <h4 style={{ fontSize: 14 }}>Check in evacuee at {selectedShelter.name}</h4>
                  <div className="form-row">
                    <div className="form-group">
                      <label className="form-label" htmlFor="evac-fullname">
                        Full name
                      </label>
                      <input
                        id="evac-fullname"
                        type="text"
                        className="form-control"
                        maxLength={150}
                        value={fullName}
                        onChange={(e) => setFullName(e.target.value)}
                        placeholder="Meena Devi"
                        required
                      />
                    </div>
                    <div className="form-group">
                      <label className="form-label" htmlFor="evac-age">
                        Age
                      </label>
                      <input
                        id="evac-age"
                        type="number"
                        className="form-control"
                        min={0}
                        max={120}
                        value={age}
                        onChange={(e) => setAge(e.target.value)}
                        required
                      />
                    </div>
                    <div className="form-group">
                      <label className="form-label" htmlFor="evac-family">
                        Family group (optional)
                      </label>
                      <input
                        id="evac-family"
                        type="text"
                        className="form-control"
                        maxLength={120}
                        value={familyGroup}
                        onChange={(e) => setFamilyGroup(e.target.value)}
                        placeholder="Family-B12"
                      />
                    </div>
                    <div className="form-group">
                      <label className="form-label" htmlFor="evac-urgency">
                        Medical urgency
                      </label>
                      <select
                        id="evac-urgency"
                        className="form-select"
                        value={urgency}
                        onChange={(e) => setUrgency(e.target.value as UrgencyLevel)}
                      >
                        {URGENCY_LEVELS.map((level) => (
                          <option key={level} value={level}>
                            {formatEnumLabel(level)}
                          </option>
                        ))}
                      </select>
                    </div>
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="evac-medical-need">
                      Medical needs or notes (optional)
                    </label>
                    <input
                      id="evac-medical-need"
                      type="text"
                      className="form-control"
                      maxLength={500}
                      value={medicalNeed}
                      onChange={(e) => setMedicalNeed(e.target.value)}
                      placeholder="Asthma inhaler, insulin, mild dehydration..."
                    />
                  </div>
                  <div>
                    <button
                      type="submit"
                      className="btn btn-primary"
                      disabled={registeringEvacuee || selectedShelterBlocked}
                    >
                      <Plus size={15} aria-hidden="true" />
                      <span>
                        {registeringEvacuee ? 'Checking in...' : 'Check in evacuee'}
                      </span>
                    </button>
                  </div>
                </form>

                <div className="table-container">
                  {loadingEvacuees ? (
                    <div className="loading-panel">
                      <div className="spinner" aria-hidden="true" />
                      <span>Loading evacuees...</span>
                    </div>
                  ) : evacuees.length === 0 ? (
                    <div className="empty-state">
                      No evacuees checked in at {selectedShelter.name} yet.
                    </div>
                  ) : (
                    <table className="data-table">
                      <thead>
                        <tr>
                          <th>ID</th>
                          <th>Evacuee</th>
                          <th>Medical notes</th>
                          <th>Triage</th>
                          <th>Stay status</th>
                          <th>Update &amp; check out</th>
                        </tr>
                      </thead>
                      <tbody>
                        {evacuees.map((ev) => {
                          const draft = triageDrafts[ev.id] ?? {
                            treatmentStatus: ev.treatmentStatus,
                            assignedMedicalNote: ev.assignedMedicalNote ?? '',
                          };
                          const urgentRow = !ev.checkedOut && ev.urgency === 'CRITICAL';
                          return (
                            <tr key={ev.id} className={urgentRow ? 'row-urgent' : undefined}>
                              <td>#{ev.id}</td>
                              <td>
                                <strong>{ev.fullName}</strong> ({ev.age} yrs)
                                <div className="form-hint">
                                  {ev.familyGroup ? `Group: ${ev.familyGroup}` : 'Individual'}
                                </div>
                              </td>
                              <td>
                                <div>{ev.medicalNeed || 'None noted'}</div>
                                {ev.assignedMedicalNote && (
                                  <div className="form-hint">
                                    Note: {ev.assignedMedicalNote}
                                  </div>
                                )}
                              </td>
                              <td>
                                <div className="table-actions">
                                  <StatusBadge value={ev.urgency} size="sm" />
                                  <StatusBadge value={ev.treatmentStatus} size="sm" />
                                </div>
                              </td>
                              <td>
                                {ev.checkedOut ? (
                                  <StatusBadge
                                    value="DISCHARGED"
                                    label="Checked out"
                                    size="sm"
                                  />
                                ) : (
                                  <StatusBadge value="OPEN" label="Checked in" size="sm" />
                                )}
                                <div className="form-hint">
                                  {formatDateTime(ev.checkedInAt)}
                                </div>
                              </td>
                              <td style={{ minWidth: 320 }}>
                                <div className="form-grid" style={{ gap: 8 }}>
                                  <div
                                    className="form-row"
                                    style={{ gridTemplateColumns: '140px 1fr', gap: 8 }}
                                  >
                                    <select
                                      className="form-select"
                                      aria-label={`Treatment status for ${ev.fullName}`}
                                      value={draft.treatmentStatus}
                                      onChange={(e) =>
                                        updateTriageDraft(ev.id, {
                                          treatmentStatus: e.target.value as TreatmentStatus,
                                        })
                                      }
                                    >
                                      {TREATMENT_STATUSES.map((ts) => (
                                        <option key={ts} value={ts}>
                                          {formatEnumLabel(ts)}
                                        </option>
                                      ))}
                                    </select>
                                    <input
                                      type="text"
                                      className="form-control"
                                      maxLength={500}
                                      placeholder="Medical note..."
                                      aria-label={`Medical note for ${ev.fullName}`}
                                      value={draft.assignedMedicalNote}
                                      onChange={(e) =>
                                        updateTriageDraft(ev.id, {
                                          assignedMedicalNote: e.target.value,
                                        })
                                      }
                                    />
                                  </div>
                                  <div className="table-actions">
                                    <button
                                      type="button"
                                      className="btn btn-secondary btn-sm"
                                      disabled={savingEvacueeId === ev.id}
                                      onClick={() => void handleSaveTriage(ev)}
                                    >
                                      <span>
                                        {savingEvacueeId === ev.id ? 'Saving...' : 'Save triage'}
                                      </span>
                                    </button>
                                    {!ev.checkedOut && (
                                      <button
                                        type="button"
                                        className="btn btn-danger btn-sm"
                                        disabled={savingEvacueeId === ev.id}
                                        onClick={() => void handleCheckout(ev)}
                                      >
                                        <LogOut size={13} aria-hidden="true" />
                                        <span>Check out</span>
                                      </button>
                                    )}
                                  </div>
                                </div>
                              </td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  )}
                </div>
              </>
            )}
          </div>
        </section>
      )}
    </div>
  );
}

export default SheltersPage;
