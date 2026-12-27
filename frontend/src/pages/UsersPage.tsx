import { useState } from 'react';
import type { FormEvent } from 'react';
import { CheckCircle2, Eye, EyeOff, Shield, UserPlus, Users } from 'lucide-react';
import { authApi } from '../api/endpoints';
import { ErrorBanner } from '../components/ErrorBanner';
import { StatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { ROLES } from '../types/api';
import type { Role, UserSummary } from '../types/api';
import { formatDateTime, formatEnumLabel } from '../utils/format';

export function UsersPage() {
  const { hasRole } = useAuth();
  const isAuthority = hasRole('AUTHORITY');

  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [role, setRole] = useState<Role>('RESCUE_LEAD');

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [createdUsers, setCreatedUsers] = useState<UserSummary[]>([]);

  if (!isAuthority) {
    return (
      <div className="alert-banner alert-danger" role="alert">
        Only Authority accounts can create staff and user logins.
      </div>
    );
  }

  async function handleProvisionUser(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setNotice(null);

    if (password.length < 6 || password.length > 72) {
      setError('Password must be between 6 and 72 characters.');
      return;
    }

    setSubmitting(true);
    try {
      const created = await authApi.createUser({
        name: name.trim(),
        email: email.trim(),
        password,
        role,
      });
      setCreatedUsers((prev) => [created, ...prev]);
      setNotice(
        `Created account #${created.id} for "${created.name}" (${created.email}) as ${formatEnumLabel(created.role)}.`,
      );
      setName('');
      setEmail('');
      setPassword('');
      setRole('RESCUE_LEAD');
    } catch (err) {
      setError(err);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div>
          <h2 className="page-title">Staff &amp; User Accounts</h2>
          <p className="page-subtitle">
            Issue logins for rescue leads, warehouse managers, shelter coordinators, and agency
            administrators.
          </p>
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

      <div className="split-layout">
        <section className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">
                <UserPlus size={16} style={{ verticalAlign: 'text-bottom', marginRight: 6 }} />
                Create Staff Account
              </h3>
              <p className="card-subtitle">
                New operators can sign in right away with the temporary password you set.
              </p>
            </div>
          </div>
          <div className="card-body">
            <form className="form-grid" onSubmit={(e) => void handleProvisionUser(e)}>
              <div className="form-row">
                <div className="form-group">
                  <label className="form-label" htmlFor="provision-name">
                    Full name
                  </label>
                  <input
                    id="provision-name"
                    type="text"
                    className="form-control"
                    maxLength={120}
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    placeholder="Priya Nair"
                    required
                  />
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="provision-email">
                    Email address
                  </label>
                  <input
                    id="provision-email"
                    type="email"
                    className="form-control"
                    maxLength={180}
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="operator@example.org"
                    required
                  />
                </div>
              </div>

              <div className="form-row">
                <div className="form-group">
                  <label className="form-label" htmlFor="provision-password">
                    Initial password
                  </label>
                  <div className="password-field">
                    <input
                      id="provision-password"
                      type={showPassword ? 'text' : 'password'}
                      className="form-control"
                      minLength={6}
                      maxLength={72}
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder="6–72 characters"
                      required
                    />
                    <button
                      type="button"
                      className="password-toggle-btn"
                      onClick={() => setShowPassword((prev) => !prev)}
                      aria-label={showPassword ? 'Hide password' : 'Show password'}
                    >
                      {showPassword ? <EyeOff size={15} /> : <Eye size={15} />}
                    </button>
                  </div>
                  <span className="form-hint">Must be 6 to 72 characters.</span>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="provision-role">
                    Assigned role
                  </label>
                  <select
                    id="provision-role"
                    className="form-select"
                    value={role}
                    onChange={(e) => setRole(e.target.value as Role)}
                  >
                    {ROLES.map((r) => (
                      <option key={r} value={r}>
                        {formatEnumLabel(r)}
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              <div>
                <button type="submit" className="btn btn-primary" disabled={submitting}>
                  <Shield size={15} aria-hidden="true" />
                  <span>{submitting ? 'Creating account...' : 'Create account'}</span>
                </button>
              </div>
            </form>
          </div>
        </section>

        <section className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">
                <Users size={16} style={{ verticalAlign: 'text-bottom', marginRight: 6 }} />
                Created This Session ({createdUsers.length})
              </h3>
              <p className="card-subtitle">
                Note the account ID if assigning a Rescue Lead to a new rescue team.
              </p>
            </div>
          </div>

          <div className="table-container">
            {createdUsers.length === 0 ? (
              <div className="empty-state">
                No accounts created in this session yet.
              </div>
            ) : (
              <table className="data-table">
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>Name</th>
                    <th>Email</th>
                    <th>Role</th>
                    <th>Created</th>
                  </tr>
                </thead>
                <tbody>
                  {createdUsers.map((created) => (
                    <tr key={created.id}>
                      <td>#{created.id}</td>
                      <td>
                        <strong>{created.name}</strong>
                      </td>
                      <td>{created.email}</td>
                      <td>
                        <StatusBadge value={created.role} size="sm" />
                      </td>
                      <td>{formatDateTime(created.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </section>
      </div>
    </div>
  );
}

export default UsersPage;
