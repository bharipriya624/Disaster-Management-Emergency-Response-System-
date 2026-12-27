import { useState } from 'react';
import type { FormEvent } from 'react';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import { Eye, EyeOff, X } from 'lucide-react';
import { AuthLayout } from '../components/AuthLayout';
import { ErrorBanner } from '../components/ErrorBanner';
import { useAuth } from '../context/AuthContext';

export function LoginPage() {
  const { isAuthenticated, loading, authNotice, clearAuthNotice, login } = useAuth();
  const navigate = useNavigate();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<unknown>(null);

  if (loading) {
    return (
      <AuthLayout
        asideTitle="Coordinated disaster response and relief operations."
        asideDescription="Sign in to track active incidents, dispatch rescue teams, manage shelter beds, and monitor cyclone advisories."
      >
        <div className="loading-panel" role="status" aria-live="polite">
          <div className="spinner" aria-hidden="true" />
          <span>Loading your session...</span>
        </div>
      </AuthLayout>
    );
  }

  if (isAuthenticated) {
    return <Navigate to="/dashboard" replace />;
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    if (authNotice) {
      clearAuthNotice();
    }

    const trimmedEmail = email.trim();
    if (!trimmedEmail || !password) {
      setError('Enter both your email address and password.');
      return;
    }

    setSubmitting(true);
    try {
      await login({ email: trimmedEmail, password });
      navigate('/dashboard', { replace: true });
    } catch (err) {
      setError(err);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthLayout
      asideTitle="Coordinated disaster response and relief operations."
      asideDescription="Sign in to review active incidents, coordinate rescue teams, manage shelter occupancy, and monitor coastal weather warnings."
    >
      <div className="auth-panel-header">
        <h2>Sign in</h2>
        <p>Use your agency or citizen account credentials to continue.</p>
      </div>

      {authNotice && (
        <div className="alert-banner alert-warning" role="status">
          <span>{authNotice}</span>
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            onClick={clearAuthNotice}
            aria-label="Dismiss notice"
          >
            <X size={14} aria-hidden="true" />
          </button>
        </div>
      )}

      <ErrorBanner error={error} onDismiss={() => setError(null)} />

      <form onSubmit={(e) => void handleSubmit(e)} className="form-grid" noValidate>
        <div className="form-group">
          <label htmlFor="login-email" className="form-label">
            Email address
          </label>
          <input
            id="login-email"
            type="email"
            className="form-control"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="name@example.com"
            autoComplete="email"
            maxLength={180}
            required
          />
        </div>

        <div className="form-group">
          <label htmlFor="login-password" className="form-label">
            Password
          </label>
          <div className="password-field">
            <input
              id="login-password"
              type={showPassword ? 'text' : 'password'}
              className="form-control"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="Enter your password"
              autoComplete="current-password"
              maxLength={72}
              required
            />
            <button
              type="button"
              className="password-toggle-btn"
              onClick={() => setShowPassword((prev) => !prev)}
              aria-label={showPassword ? 'Hide password' : 'Show password'}
            >
              {showPassword ? <EyeOff size={16} /> : <Eye size={16} />}
            </button>
          </div>
        </div>

        <button type="submit" className="btn btn-primary auth-submit-btn" disabled={submitting}>
          {submitting ? 'Signing in...' : 'Sign in'}
        </button>
      </form>

      <div className="auth-alt-link">
        <span>Need to report an incident or request help?</span>
        <Link to="/register">Create citizen account</Link>
      </div>
    </AuthLayout>
  );
}

export default LoginPage;
