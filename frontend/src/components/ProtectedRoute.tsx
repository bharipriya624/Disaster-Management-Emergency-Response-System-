import type { ReactNode } from 'react';
import { Link, Navigate, Outlet, useLocation } from 'react-router-dom';
import { ShieldAlert } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import type { Role } from '../types/api';
import { formatEnumLabel } from '../utils/format';
import { StatusBadge } from './StatusBadge';

export interface ProtectedRouteProps {
  allowedRoles?: readonly Role[];
  children?: ReactNode;
}

export function ProtectedRoute({ allowedRoles, children }: ProtectedRouteProps) {
  const { isAuthenticated, loading, user, hasRole } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <div className="loading-panel" role="status" aria-live="polite">
        <div className="spinner" aria-hidden="true" />
        <span>Checking your session...</span>
      </div>
    );
  }

  if (!isAuthenticated || !user) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  if (allowedRoles && allowedRoles.length > 0 && !hasRole(...allowedRoles)) {
    return (
      <div className="access-denied-wrapper">
        <div className="access-denied-card" role="alert">
          <div className="access-denied-icon">
            <ShieldAlert size={24} aria-hidden="true" />
          </div>
          <div className="access-denied-body">
            <h2>You don&apos;t have access to this page</h2>
            <p>
              Your account ({user.email}) is signed in as{' '}
              <strong>{formatEnumLabel(user.role)}</strong>, which doesn&apos;t include access to{' '}
              <code>{location.pathname}</code>.
            </p>
            <div className="access-denied-roles">
              <span>Allowed roles:</span>
              {allowedRoles.map((role) => (
                <StatusBadge key={role} value={role} size="sm" />
              ))}
            </div>
            <div className="access-denied-actions">
              <Link to="/dashboard" className="btn btn-primary btn-sm">
                Back to overview
              </Link>
            </div>
          </div>
        </div>
      </div>
    );
  }

  return <>{children ?? <Outlet />}</>;
}
