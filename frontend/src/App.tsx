import { Navigate, Route, Routes } from 'react-router-dom';
import { AppShell } from './components/AppShell';
import { ProtectedRoute } from './components/ProtectedRoute';
import AnalyticsAuditPage from './pages/AnalyticsAuditPage';
import CyclonePredictionPage from './pages/CyclonePredictionPage';
import DashboardPage from './pages/DashboardPage';
import DisastersPage from './pages/DisastersPage';
import LoginPage from './pages/LoginPage';
import RegisterPage from './pages/RegisterPage';
import RescuePage from './pages/RescuePage';
import ResourcesPage from './pages/ResourcesPage';
import SheltersPage from './pages/SheltersPage';
import UsersPage from './pages/UsersPage';

export function App() {
  return (
    <Routes>
      {/* Public Auth Routes */}
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />

      {/* Authenticated Application Routes (BrowserRouter & AuthProvider are mounted in main.tsx) */}
      <Route element={<ProtectedRoute />}>
        <Route element={<AppShell />}>
          {/* Accessible to all 5 authenticated roles */}
          <Route path="/dashboard" element={<DashboardPage />} />
          <Route path="/cyclone" element={<CyclonePredictionPage />} />
          <Route path="/disasters" element={<DisastersPage />} />
          <Route path="/shelters" element={<SheltersPage />} />

          {/* Role-restricted operational routes matching backend @PreAuthorize */}
          <Route
            element={<ProtectedRoute allowedRoles={['AUTHORITY', 'RESCUE_LEAD', 'COORDINATOR']} />}
          >
            <Route path="/rescue" element={<RescuePage />} />
          </Route>

          <Route
            element={
              <ProtectedRoute
                allowedRoles={['RESOURCE_MANAGER', 'AUTHORITY', 'COORDINATOR', 'RESCUE_LEAD']}
              />
            }
          >
            <Route path="/resources" element={<ResourcesPage />} />
          </Route>

          <Route
            element={
              <ProtectedRoute
                allowedRoles={['AUTHORITY', 'RESCUE_LEAD', 'RESOURCE_MANAGER', 'COORDINATOR']}
              />
            }
          >
            <Route path="/analytics" element={<AnalyticsAuditPage />} />
          </Route>

          <Route element={<ProtectedRoute allowedRoles={['AUTHORITY']} />}>
            <Route path="/users" element={<UsersPage />} />
          </Route>
        </Route>
      </Route>

      {/* Root & fallback redirects */}
      <Route path="/" element={<Navigate to="/dashboard" replace />} />
      <Route path="*" element={<Navigate to="/dashboard" replace />} />
    </Routes>
  );
}

export default App;
