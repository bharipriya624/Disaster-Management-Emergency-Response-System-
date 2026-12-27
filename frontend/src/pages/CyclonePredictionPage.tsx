import { useCallback, useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import {
  AlertTriangle,
  CloudLightning,
  History,
  MessageSquare,
  PowerOff,
  Radio,
  RefreshCw,
  Send,
} from 'lucide-react';
import { cycloneApi } from '../api/endpoints';
import { ErrorBanner } from '../components/ErrorBanner';
import { StatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import type {
  CycloneInsightResponse,
  CyclonePredictionResponse,
  Role,
} from '../types/api';
import { formatDateTime } from '../utils/format';

const STAFF_ROLES: readonly Role[] = [
  'AUTHORITY',
  'RESCUE_LEAD',
  'RESOURCE_MANAGER',
  'COORDINATOR',
];

interface PresetInsightQuestion {
  label: string;
  question: string;
}

const PRESET_INSIGHT_QUESTIONS: readonly PresetInsightQuestion[] = [
  {
    label: 'Highest-risk coastal zones',
    question:
      'Which coastal zones are currently at highest risk based on active cyclone forecasts and incidents?',
  },
  {
    label: 'Shelter capacity check',
    question:
      'Is our current shelter capacity sufficient to handle the projected cyclone shelter bed demand?',
  },
  {
    label: 'Supplies needing restock',
    question:
      'Which relief supplies need immediate restocking or pre-positioning based on active forecasts and current inventory?',
  },
];

function parseOptionalFloat(raw: string): number | null {
  const trimmed = raw.trim();
  if (!trimmed) {
    return null;
  }
  const num = Number(trimmed);
  return Number.isFinite(num) ? num : null;
}

export function CyclonePredictionPage() {
  const { hasRole } = useAuth();
  const isAuthority = hasRole('AUTHORITY');
  const isStaff = hasRole(...STAFF_ROLES);

  const [viewMode, setViewMode] = useState<'active' | 'history'>('active');
  const [regionFilter, setRegionFilter] = useState('');
  const [forecasts, setForecasts] = useState<CyclonePredictionResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [listError, setListError] = useState<unknown>(null);
  const [deactivatingId, setDeactivatingId] = useState<number | null>(null);
  const [actionBanner, setActionBanner] = useState<{
    tone: 'success' | 'danger' | 'info';
    text: string;
  } | null>(null);

  const [region, setRegion] = useState('East Coast - Bay of Bengal');
  const [seaSurfaceTempC, setSeaSurfaceTempC] = useState('30.5');
  const [atmosphericPressureHpa, setAtmosphericPressureHpa] = useState('968');
  const [windSpeedKmph, setWindSpeedKmph] = useState('135');
  const [humidityPercent, setHumidityPercent] = useState('88');
  const [forecastHorizonDays, setForecastHorizonDays] = useState('3');
  const [fetchLiveWeather, setFetchLiveWeather] = useState(false);
  const [predicting, setPredicting] = useState(false);
  const [predictError, setPredictError] = useState<unknown>(null);

  const [question, setQuestion] = useState('');
  const [askingInsight, setAskingInsight] = useState(false);
  const [insightError, setInsightError] = useState<unknown>(null);
  const [insight, setInsight] = useState<CycloneInsightResponse | null>(null);

  const loadForecasts = useCallback(
    async (mode: 'active' | 'history', regionQuery?: string) => {
      setLoading(true);
      setListError(null);
      try {
        if (mode === 'history' && isStaff) {
          const data = await cycloneApi.getHistory();
          setForecasts(data);
        } else {
          const trimmed = regionQuery?.trim();
          const data = await cycloneApi.getActive(trimmed || undefined);
          setForecasts(data);
        }
      } catch (err) {
        setListError(err);
      } finally {
        setLoading(false);
      }
    },
    [isStaff],
  );

  useEffect(() => {
    void loadForecasts(viewMode, regionFilter);
  }, [loadForecasts, viewMode]);

  function applyHighRiskPreset() {
    setRegion('East Coast - Bay of Bengal');
    setSeaSurfaceTempC('30.8');
    setAtmosphericPressureHpa('962');
    setWindSpeedKmph('148');
    setHumidityPercent('90');
    setForecastHorizonDays('3');
    setFetchLiveWeather(false);
    setPredictError(null);
  }

  function applyModeratePreset() {
    setRegion('South Harbor Corridor');
    setSeaSurfaceTempC('27.4');
    setAtmosphericPressureHpa('1002');
    setWindSpeedKmph('48');
    setHumidityPercent('74');
    setForecastHorizonDays('5');
    setFetchLiveWeather(false);
    setPredictError(null);
  }

  async function handlePredictSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPredictError(null);
    setActionBanner(null);

    const trimmedRegion = region.trim();
    if (!trimmedRegion) {
      setPredictError('Target coastal region is required.');
      return;
    }

    const horizon = Number(forecastHorizonDays);
    if (!Number.isInteger(horizon) || horizon < 1 || horizon > 14) {
      setPredictError('Forecast horizon must be an integer between 1 and 14 days.');
      return;
    }

    const sst = parseOptionalFloat(seaSurfaceTempC);
    const pressure = parseOptionalFloat(atmosphericPressureHpa);
    const wind = parseOptionalFloat(windSpeedKmph);
    const humidity = parseOptionalFloat(humidityPercent);

    if (!fetchLiveWeather && (sst === null || pressure === null || wind === null || humidity === null)) {
      setPredictError(
        'Provide all four weather readings (sea surface temp, pressure, wind speed, humidity) or enable live weather fetch.',
      );
      return;
    }

    setPredicting(true);
    try {
      const created = await cycloneApi.predict({
        region: trimmedRegion,
        seaSurfaceTempC: sst,
        atmosphericPressureHpa: pressure,
        windSpeedKmph: wind,
        humidityPercent: humidity,
        forecastHorizonDays: horizon,
        fetchLiveWeather,
      });

      setActionBanner({
        tone: created.earlyWarningTriggered ? 'danger' : 'success',
        text: created.earlyWarningTriggered
          ? `Forecast #${created.predictionId} saved (${created.cycloneProbabilityPercent}%): early warning alert sent across all roles.`
          : `Forecast #${created.predictionId} saved for ${created.region} (${created.cycloneProbabilityPercent}% probability).`,
      });

      setViewMode('active');
      await loadForecasts('active', regionFilter);
    } catch (err) {
      setPredictError(err);
    } finally {
      setPredicting(false);
    }
  }

  async function handleDeactivate(predictionId: number) {
    setListError(null);
    setActionBanner(null);
    setDeactivatingId(predictionId);
    try {
      await cycloneApi.deactivate(predictionId);
      setActionBanner({
        tone: 'info',
        text: `Forecast #${predictionId} deactivated and archived.`,
      });
      await loadForecasts(viewMode, regionFilter);
    } catch (err) {
      setListError(err);
    } finally {
      setDeactivatingId(null);
    }
  }

  async function submitInsightQuestion(rawQuestion: string) {
    const trimmed = rawQuestion.trim();
    if (!trimmed) {
      setInsightError('Enter a question or select one of the quick prompts.');
      return;
    }
    setQuestion(trimmed);
    setInsightError(null);
    setAskingInsight(true);
    try {
      const response = await cycloneApi.askInsight({ question: trimmed });
      setInsight(response);
    } catch (err) {
      setInsightError(err);
    } finally {
      setAskingInsight(false);
    }
  }

  function handleInsightFormSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    void submitInsightQuestion(question);
  }

  function handleRegionFilterSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    void loadForecasts(viewMode, regionFilter);
  }

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div>
          <h2 className="page-title">Cyclone Forecasts &amp; Early Warnings</h2>
          <p className="page-subtitle">
            Coastal advisories, projected landfall windows, and shelter or supply demand sizing.
          </p>
        </div>

        <div className="header-actions">
          {isStaff && (
            <div className="tabs" style={{ marginBottom: 0, borderBottom: 'none', paddingBottom: 0 }}>
              <button
                type="button"
                className={`tab-btn ${viewMode === 'active' ? 'active' : ''}`}
                onClick={() => setViewMode('active')}
              >
                <Radio size={13} style={{ marginRight: '6px', verticalAlign: 'text-bottom' }} aria-hidden="true" />
                Active
              </button>
              <button
                type="button"
                className={`tab-btn ${viewMode === 'history' ? 'active' : ''}`}
                onClick={() => setViewMode('history')}
              >
                <History size={13} style={{ marginRight: '6px', verticalAlign: 'text-bottom' }} aria-hidden="true" />
                History
              </button>
            </div>
          )}

          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => void loadForecasts(viewMode, regionFilter)}
            disabled={loading}
          >
            <RefreshCw size={14} className={loading ? 'spin' : ''} aria-hidden="true" />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      {actionBanner && (
        <div
          className={`alert-banner ${
            actionBanner.tone === 'danger'
              ? 'alert-danger'
              : actionBanner.tone === 'success'
                ? 'alert-success'
                : 'alert-info'
          }`}
          role="status"
        >
          <span>{actionBanner.text}</span>
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            onClick={() => setActionBanner(null)}
          >
            Dismiss
          </button>
        </div>
      )}

      {(isAuthority || isStaff) && (
        <div className={isAuthority ? 'grid-2' : 'stack-md'}>
          {isAuthority && (
            <section className="card">
              <div className="card-header">
                <div>
                  <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    <CloudLightning size={16} aria-hidden="true" />
                    <span>New Forecast Assessment</span>
                  </h3>
                  <p className="card-subtitle">
                    Probabilities of 75% or higher automatically dispatch a coastal warning.
                  </p>
                </div>
                <div className="header-actions">
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={applyHighRiskPreset}
                  >
                    Severe sample
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={applyModeratePreset}
                  >
                    Moderate sample
                  </button>
                </div>
              </div>
              <div className="card-body stack-md">
                <ErrorBanner error={predictError} onDismiss={() => setPredictError(null)} />

                <form onSubmit={(e) => void handlePredictSubmit(e)} className="form-grid" noValidate>
                  <div className="form-row">
                    <div className="form-group">
                      <label htmlFor="cyclone-region" className="form-label">
                        Region or coastal belt
                      </label>
                      <input
                        id="cyclone-region"
                        type="text"
                        className="form-control"
                        value={region}
                        onChange={(e) => setRegion(e.target.value)}
                        placeholder="East Coast - Bay of Bengal"
                        maxLength={180}
                        required
                      />
                    </div>
                    <div className="form-group">
                      <label htmlFor="cyclone-horizon" className="form-label">
                        Horizon (days, 1–14)
                      </label>
                      <input
                        id="cyclone-horizon"
                        type="number"
                        className="form-control"
                        min={1}
                        max={14}
                        step={1}
                        value={forecastHorizonDays}
                        onChange={(e) => setForecastHorizonDays(e.target.value)}
                        required
                      />
                    </div>
                  </div>

                  <div className="form-row">
                    <div className="form-group">
                      <label htmlFor="cyclone-sst" className="form-label">
                        Sea surface temp (&deg;C)
                      </label>
                      <input
                        id="cyclone-sst"
                        type="number"
                        className="form-control"
                        min={15}
                        max={40}
                        step="0.1"
                        value={seaSurfaceTempC}
                        onChange={(e) => setSeaSurfaceTempC(e.target.value)}
                        placeholder="30.5"
                      />
                    </div>
                    <div className="form-group">
                      <label htmlFor="cyclone-pressure" className="form-label">
                        Pressure (hPa)
                      </label>
                      <input
                        id="cyclone-pressure"
                        type="number"
                        className="form-control"
                        min={850}
                        max={1050}
                        step="0.5"
                        value={atmosphericPressureHpa}
                        onChange={(e) => setAtmosphericPressureHpa(e.target.value)}
                        placeholder="968"
                      />
                    </div>
                  </div>

                  <div className="form-row">
                    <div className="form-group">
                      <label htmlFor="cyclone-wind" className="form-label">
                        Wind speed (km/h)
                      </label>
                      <input
                        id="cyclone-wind"
                        type="number"
                        className="form-control"
                        min={0}
                        max={400}
                        step="1"
                        value={windSpeedKmph}
                        onChange={(e) => setWindSpeedKmph(e.target.value)}
                        placeholder="135"
                      />
                    </div>
                    <div className="form-group">
                      <label htmlFor="cyclone-humidity" className="form-label">
                        Humidity (%)
                      </label>
                      <input
                        id="cyclone-humidity"
                        type="number"
                        className="form-control"
                        min={0}
                        max={100}
                        step="1"
                        value={humidityPercent}
                        onChange={(e) => setHumidityPercent(e.target.value)}
                        placeholder="88"
                      />
                    </div>
                  </div>

                  <label className="form-checkbox">
                    <input
                      type="checkbox"
                      checked={fetchLiveWeather}
                      onChange={(e) => setFetchLiveWeather(e.target.checked)}
                    />
                    <span>
                      Pull live weather feed when available (uses readings above as fallback)
                    </span>
                  </label>

                  <button type="submit" className="btn btn-primary" disabled={predicting}>
                    <CloudLightning size={15} aria-hidden="true" />
                    <span>{predicting ? 'Generating forecast...' : 'Run forecast'}</span>
                  </button>
                </form>
              </div>
            </section>
          )}

          {isStaff && (
            <section className="card">
              <div className="card-header">
                <div>
                  <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    <MessageSquare size={16} aria-hidden="true" />
                    <span>Operational Readiness Q&amp;A</span>
                  </h3>
                  <p className="card-subtitle">
                    Ask questions about current storm tracks, shelter headroom, and stock levels.
                  </p>
                </div>
              </div>
              <div className="card-body stack-md">
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px' }}>
                  {PRESET_INSIGHT_QUESTIONS.map((preset) => (
                    <button
                      key={preset.label}
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={askingInsight}
                      onClick={() => void submitInsightQuestion(preset.question)}
                    >
                      {preset.label}
                    </button>
                  ))}
                </div>

                <ErrorBanner error={insightError} onDismiss={() => setInsightError(null)} />

                <form onSubmit={handleInsightFormSubmit} className="form-grid" noValidate>
                  <div className="form-group">
                    <label htmlFor="insight-question" className="form-label">
                      Question
                    </label>
                    <textarea
                      id="insight-question"
                      className="form-textarea"
                      value={question}
                      onChange={(e) => setQuestion(e.target.value)}
                      placeholder="Ask about high-risk coastal zones, shelter capacity, or supply restocking..."
                      maxLength={1000}
                      required
                    />
                  </div>
                  <button type="submit" className="btn btn-primary" disabled={askingInsight}>
                    <Send size={14} aria-hidden="true" />
                    <span>{askingInsight ? 'Checking...' : 'Get summary'}</span>
                  </button>
                </form>

                {insight && (
                  <div
                    className="alert-banner alert-info"
                    style={{ flexDirection: 'column', gap: '8px' }}
                    role="region"
                    aria-label="Operational Summary Response"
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
                      <strong>Briefing ({insight.aiProviderUsed})</strong>
                      <span style={{ fontSize: '11.5px' }}>
                        {insight.activeForecastCount} forecasts · {insight.activeIncidentCount}{' '}
                        incidents · {formatDateTime(insight.generatedAt)}
                      </span>
                    </div>
                    <p style={{ fontSize: '12.5px', fontWeight: 600 }}>{insight.question}</p>
                    <p style={{ fontSize: '13px', whiteSpace: 'pre-line' }}>{insight.answer}</p>
                  </div>
                )}
              </div>
            </section>
          )}
        </div>
      )}

      <section className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">
              {viewMode === 'history' ? 'Forecast Archive' : 'Active Cyclone Forecasts'}
            </h3>
            <p className="card-subtitle">
              {forecasts.length} forecast{forecasts.length === 1 ? '' : 's'}
              {viewMode === 'active' && regionFilter.trim() ? ` matching "${regionFilter.trim()}"` : ''}
            </p>
          </div>

          {viewMode === 'active' && (
            <form onSubmit={handleRegionFilterSubmit} className="filter-bar">
              <div className="form-group">
                <input
                  type="text"
                  className="form-control"
                  value={regionFilter}
                  onChange={(e) => setRegionFilter(e.target.value)}
                  placeholder="Filter by region..."
                  maxLength={180}
                  aria-label="Filter active forecasts by region"
                />
              </div>
              <button type="submit" className="btn btn-secondary btn-sm">
                Filter
              </button>
              {regionFilter && (
                <button
                  type="button"
                  className="btn btn-ghost btn-sm"
                  onClick={() => {
                    setRegionFilter('');
                    void loadForecasts('active', '');
                  }}
                >
                  Clear
                </button>
              )}
            </form>
          )}
        </div>

        <div className="card-body">
          <ErrorBanner
            error={listError}
            onRetry={() => void loadForecasts(viewMode, regionFilter)}
            onDismiss={() => setListError(null)}
            className="stack-md"
          />

          {loading ? (
            <div className="loading-panel" role="status" aria-live="polite">
              <div className="spinner" aria-hidden="true" />
              <span>Loading forecasts...</span>
            </div>
          ) : forecasts.length === 0 ? (
            <div className="empty-state">
              {viewMode === 'history'
                ? 'No archived cyclone forecasts found.'
                : 'No active cyclone forecasts match the current filter.'}
            </div>
          ) : (
            <div className="grid-2">
              {forecasts.map((forecast) => (
                <article
                  key={forecast.predictionId}
                  className="card"
                  style={{
                    borderColor: forecast.earlyWarningTriggered
                      ? 'var(--danger-border)'
                      : 'var(--border-subtle)',
                  }}
                >
                  <div className="card-header">
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                        <strong style={{ fontSize: '15px' }}>{forecast.region}</strong>
                        <StatusBadge value={forecast.predictedSeverity} size="sm" />
                        <StatusBadge
                          value={forecast.active ? 'ACTIVE' : 'CLOSED'}
                          tone={forecast.active ? 'info' : 'neutral'}
                          label={forecast.active ? 'Active' : 'Archived'}
                          size="sm"
                        />
                        {forecast.earlyWarningTriggered && (
                          <StatusBadge
                            value="EARLY_WARNING"
                            tone="critical"
                            label="Early Warning"
                            size="sm"
                          />
                        )}
                      </div>
                      <span className="card-subtitle">
                        #{forecast.predictionId} · {forecast.aiProviderUsed} ·{' '}
                        {formatDateTime(forecast.createdAt)}
                      </span>
                    </div>

                    <div style={{ textAlign: 'right' }}>
                      <div
                        className="tabular-nums"
                        style={{
                          fontSize: '21px',
                          fontWeight: 600,
                          color:
                            forecast.cycloneProbabilityPercent >= 75
                              ? 'var(--danger)'
                              : 'var(--text-primary)',
                        }}
                      >
                        {forecast.cycloneProbabilityPercent}%
                      </div>
                      <div className="form-hint">Probability</div>
                    </div>
                  </div>

                  <div className="card-body stack-md">
                    <p style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
                      {forecast.riskSummary}
                    </p>

                    <div className="form-row" style={{ gap: '8px' }}>
                      <div>
                        <div className="form-hint">Estimated landfall</div>
                        <strong>{forecast.estimatedLandfallWindow}</strong>
                      </div>
                      <div>
                        <div className="form-hint">Horizon</div>
                        <strong>{forecast.forecastHorizonDays} day(s)</strong>
                      </div>
                    </div>

                    <div>
                      <div className="form-hint" style={{ marginBottom: '4px' }}>
                        Projected impact areas
                      </div>
                      <div className="zone-chip-list">
                        {forecast.projectedImpactZones.length === 0 ? (
                          <span className="zone-chip">Unspecified area</span>
                        ) : (
                          forecast.projectedImpactZones.map((zone) => (
                            <span key={zone} className="zone-chip">
                              {zone}
                            </span>
                          ))
                        )}
                      </div>
                    </div>

                    <div
                      className="tabular-nums"
                      style={{
                        display: 'grid',
                        gridTemplateColumns: 'repeat(2, minmax(0, 1fr))',
                        gap: '8px',
                        padding: '10px 12px',
                        borderRadius: 'var(--radius-sm)',
                        background: 'var(--bg-surface-muted)',
                        border: '1px solid var(--border-subtle)',
                        fontSize: '12.5px',
                      }}
                    >
                      <div>
                        <span className="form-hint">Shelter beds:</span>{' '}
                        <strong>{forecast.recommendedShelterBeds.toLocaleString()}</strong>
                      </div>
                      <div>
                        <span className="form-hint">Food packets:</span>{' '}
                        <strong>{forecast.recommendedFoodPackets.toLocaleString()}</strong>
                      </div>
                      <div>
                        <span className="form-hint">Drinking water:</span>{' '}
                        <strong>{forecast.recommendedWaterLiters.toLocaleString()} L</strong>
                      </div>
                      <div>
                        <span className="form-hint">Medical kits:</span>{' '}
                        <strong>{forecast.recommendedMedicalKits.toLocaleString()}</strong>
                      </div>
                    </div>

                    <div
                      className="tabular-nums"
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        flexWrap: 'wrap',
                        gap: '8px',
                        fontSize: '12px',
                        color: 'var(--text-muted)',
                      }}
                    >
                      <span>
                        SST {forecast.seaSurfaceTempC}&deg;C · {forecast.atmosphericPressureHpa} hPa ·
                        Wind {forecast.windSpeedKmph} km/h · RH {forecast.humidityPercent}%
                      </span>

                      {isAuthority && forecast.active && (
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          disabled={deactivatingId === forecast.predictionId}
                          onClick={() => void handleDeactivate(forecast.predictionId)}
                        >
                          <PowerOff size={13} aria-hidden="true" />
                          <span>
                            {deactivatingId === forecast.predictionId
                              ? 'Archiving...'
                              : 'Archive'}
                          </span>
                        </button>
                      )}
                    </div>

                    {forecast.earlyWarningTriggered && (
                      <div
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: '6px',
                          fontSize: '12px',
                          color: 'var(--danger)',
                          fontWeight: 500,
                        }}
                      >
                        <AlertTriangle size={14} aria-hidden="true" />
                        <span>Early warning alert dispatched across all channels.</span>
                      </div>
                    )}
                  </div>
                </article>
              ))}
            </div>
          )}
        </div>
      </section>
    </div>
  );
}

export default CyclonePredictionPage;
