import { AlertCircle, RefreshCw, X } from 'lucide-react';
import { extractApiError } from '../api/client';

export interface ErrorBannerProps {
  error: unknown;
  title?: string;
  onDismiss?: () => void;
  onRetry?: () => void;
  className?: string;
}

export function ErrorBanner({
  error,
  title,
  onDismiss,
  onRetry,
  className = '',
}: ErrorBannerProps) {
  if (!error) {
    return null;
  }

  const parsed = extractApiError(error);
  const heading =
    title ??
    (parsed.status === 403
      ? 'Permission required'
      : parsed.status === 409
        ? 'Already recorded'
        : parsed.validationErrors
          ? 'Please check the form'
          : 'Unable to complete request');

  return (
    <div className={`error-banner ${className}`.trim()} role="alert" aria-live="polite">
      <div className="error-banner-icon">
        <AlertCircle size={17} aria-hidden="true" />
      </div>
      <div className="error-banner-content">
        <div className="error-banner-header">
          <strong className="error-banner-title">{heading}</strong>
          {parsed.status !== null && (
            <span className="error-banner-code">{parsed.status}</span>
          )}
        </div>
        <p className="error-banner-message">{parsed.message}</p>
        {parsed.validationErrors && (
          <ul className="error-banner-list">
            {Object.entries(parsed.validationErrors).map(([field, detail]) => (
              <li key={field}>
                <span className="error-banner-field">{field}:</span> {detail}
              </li>
            ))}
          </ul>
        )}
      </div>
      <div className="error-banner-actions">
        {onRetry && (
          <button type="button" className="btn btn-secondary btn-sm" onClick={onRetry}>
            <RefreshCw size={14} aria-hidden="true" />
            <span>Try again</span>
          </button>
        )}
        {onDismiss && (
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            onClick={onDismiss}
            aria-label="Dismiss error"
          >
            <X size={15} aria-hidden="true" />
          </button>
        )}
      </div>
    </div>
  );
}
