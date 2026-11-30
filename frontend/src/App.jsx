import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import { ProtectedRoute } from './components/ProtectedRoute';
import { HomePage } from './pages/HomePage';
import { LoginPage } from './pages/LoginPage';
import { RegisterPage } from './pages/RegisterPage';
import { PlansPage } from './pages/PlansPage';
import { ProfileSelectPage } from './pages/ProfileSelectPage';
import { ProfileManagePage } from './pages/ProfileManagePage';
import { CatalogPage } from './pages/CatalogPage';
import { ContentDetailPage } from './pages/ContentDetailPage';
import { MyListPage } from './pages/MyListPage';
import { ActivityPage } from './pages/ActivityPage';
import { PlayerPage } from './pages/PlayerPage';

export function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />

          <Route
            path="/plans"
            element={
              <ProtectedRoute>
                <PlansPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/subscriptions"
            element={
              <ProtectedRoute>
                <PlansPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/profiles"
            element={
              <ProtectedRoute requireSubscription>
                <ProfileSelectPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/profiles/manage"
            element={
              <ProtectedRoute>
                <ProfileManagePage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/mi-lista"
            element={
              <ProtectedRoute requireSubscription>
                <MyListPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/profiles/:profileId/mi-lista"
            element={
              <ProtectedRoute requireSubscription>
                <MyListPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/profiles/:profileId/catalog"
            element={
              <ProtectedRoute requireSubscription>
                <CatalogPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/profiles/:profileId/catalog/:contentId"
            element={
              <ProtectedRoute requireSubscription>
                <ContentDetailPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/profiles/:profileId/activity"
            element={
              <ProtectedRoute requireSubscription>
                <ActivityPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/profiles/:profileId/player"
            element={
              <ProtectedRoute requireSubscription>
                <PlayerPage />
              </ProtectedRoute>
            }
          />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}

export default App;
