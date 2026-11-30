import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

export function ProtectedRoute({ children, requireSubscription = false }) {
  const { loading, account, activeSubscription, justLoggedOut, serviceError, refreshSession } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <div className="cc-loading-screen" role="status" aria-live="polite">
        Verificando sesión…
      </div>
    );
  }

  if (serviceError && !account) {
    return (
      <main className="cc-auth-page">
        <div className="cc-auth-card">
          <h1>Servicio no disponible</h1>
          <p className="cc-alert cc-alert-error" role="alert">
            {serviceError}
          </p>
          <button type="button" className="cc-btn cc-btn-primary cc-btn-full" onClick={refreshSession}>
            Reintentar conexión
          </button>
        </div>
      </main>
    );
  }

  if (!account) {
    return (
      <Navigate
        to={justLoggedOut ? '/login?logout=1' : '/login'}
        state={{ from: location.pathname + location.search }}
        replace
      />
    );
  }

  if (requireSubscription && !activeSubscription) {
    return <Navigate to="/plans?required=1" replace />;
  }

  return children;
}
