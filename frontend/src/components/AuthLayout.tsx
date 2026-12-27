import type { ReactNode } from 'react';
import { Shield } from 'lucide-react';

export interface AuthLayoutProps {
  asideTitle: string;
  asideDescription: string;
  children: ReactNode;
}

export function AuthLayout({ asideTitle, asideDescription, children }: AuthLayoutProps) {
  return (
    <div className="auth-split">
      <aside className="auth-aside" aria-label="Portal overview">
        <div className="auth-aside-brand">
          <div className="brand-mark">
            <Shield size={18} aria-hidden="true" />
          </div>
          <div>
            <div className="auth-aside-name">Coastal Relief</div>
            <div className="auth-aside-org">District Emergency &amp; Shelter Operations</div>
          </div>
        </div>

        <div className="auth-aside-copy">
          <h1>{asideTitle}</h1>
          <p>{asideDescription}</p>

          <ul className="auth-scope-list">
            <li>
              <span className="auth-scope-dot" aria-hidden="true" />
              <span>Hazard reporting and live distress request triage</span>
            </li>
            <li>
              <span className="auth-scope-dot" aria-hidden="true" />
              <span>Rescue unit dispatch and field mission tracking</span>
            </li>
            <li>
              <span className="auth-scope-dot" aria-hidden="true" />
              <span>Shelter capacity monitoring and relief supply stock</span>
            </li>
          </ul>
        </div>

        <div className="auth-aside-footer">
          For urgent life-safety emergencies, contact local emergency dispatch directly if network
          access is unavailable.
        </div>
      </aside>

      <main className="auth-main">
        <div className="auth-panel">
          <div className="auth-mobile-brand">
            <div className="brand-mark">
              <Shield size={17} aria-hidden="true" />
            </div>
            <div>
              <div style={{ fontWeight: 600, fontSize: '14px' }}>Coastal Relief</div>
              <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                Emergency &amp; Shelter Operations
              </div>
            </div>
          </div>
          {children}
        </div>
      </main>
    </div>
  );
}
