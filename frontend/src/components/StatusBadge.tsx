import { formatEnumLabel } from '../utils/format';

export type BadgeTone =
  | 'neutral'
  | 'info'
  | 'success'
  | 'warning'
  | 'danger'
  | 'critical'
  | 'purple';

export interface StatusBadgeProps {
  value: string;
  tone?: BadgeTone;
  label?: string;
  size?: 'sm' | 'md';
  pulse?: boolean;
  className?: string;
}

const VALUE_TONE_MAP: Record<string, BadgeTone> = {
  CRITICAL: 'critical',
  HIGH: 'danger',
  MEDIUM: 'warning',
  LOW: 'info',

  ACTIVE: 'danger',
  CONTAINED: 'warning',
  RESOLVED: 'success',
  CLOSED: 'neutral',

  PENDING: 'warning',
  DISPATCHED: 'info',
  IN_PROGRESS: 'purple',

  AVAILABLE: 'success',
  DEPLOYED: 'info',
  OFF_DUTY: 'neutral',

  ASSIGNED: 'info',
  EN_ROUTE: 'warning',
  COMPLETED: 'success',

  PRE_OPENED: 'info',
  OPEN: 'success',
  FULL: 'critical',

  WAITING: 'warning',
  IN_TREATMENT: 'info',
  STABILIZED: 'success',
  DISCHARGED: 'neutral',

  AUTHORITY: 'purple',
  RESCUE_LEAD: 'danger',
  RESOURCE_MANAGER: 'info',
  COORDINATOR: 'success',
  CITIZEN: 'neutral',

  CYCLONE_EARLY_WARNING: 'warning',
  CRITICAL_DISASTER_ALERT: 'critical',
  RESCUE_DISPATCH_ORDER: 'info',
  LOW_STOCK_WARNING: 'warning',
  SHELTER_CAPACITY_ALERT: 'danger',
  GENERAL_ALERT: 'neutral',

  WHATSAPP: 'success',
  EMAIL: 'info',
  CONSOLE: 'neutral',
  IMMEDIATE: 'critical',
  LOW_STOCK: 'danger',
  NEAR_CAPACITY: 'warning',
};

export function resolveBadgeTone(value: string): BadgeTone {
  const normalized = value.trim().toUpperCase().replace(/\s+/g, '_');
  return VALUE_TONE_MAP[normalized] ?? 'neutral';
}

export function formatBadgeLabel(value: string): string {
  return formatEnumLabel(value);
}

export function StatusBadge({
  value,
  tone,
  label,
  size = 'sm',
  pulse = false,
  className = '',
}: StatusBadgeProps) {
  const resolvedTone = tone ?? resolveBadgeTone(value);
  const displayLabel = label ?? formatBadgeLabel(value);
  const classes = ['badge', `badge-${resolvedTone}`, `badge-${size}`, className]
    .filter(Boolean)
    .join(' ');

  return (
    <span className={classes}>
      {(pulse || resolvedTone === 'critical' || resolvedTone === 'danger' || resolvedTone === 'success') && (
        <span className="badge-dot" aria-hidden="true" />
      )}
      <span>{displayLabel}</span>
    </span>
  );
}
