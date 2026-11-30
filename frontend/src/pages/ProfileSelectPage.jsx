import { useEffect } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { CreditCard, LogOut, Plus, SlidersHorizontal } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export function ProfileSelectPage() {
  const { account, profiles, activeSubscription, activePlan, selectProfile, refreshSession, logout } = useAuth();
  const navigate = useNavigate();

  useEffect(() => {
    refreshSession();
  }, [refreshSession]);

  if (!account) return null;

  const activeProfiles = profiles.filter((p) => p.active);
  const maxProfiles = activePlan?.maxProfiles ?? 0;

  const handleChoose = (profile) => {
    if (!profile.active) return;
    selectProfile(profile);
    navigate(`/profiles/${profile.profileId}/catalog`);
  };

  const handleLogout = async () => {
    await logout(() => navigate('/login?logout=1', { replace: true }));
  };

  return (
    <div className="cc-profiles-page">
      <header className="cc-profiles-header">
        <Link to="/" aria-label="CineConecta Inicio">
          <img
            src="/images/cineconecta-logo.png"
            alt="CineConecta"
            className="cc-logo-img"
            width="160"
            height="44"
          />
        </Link>

        <div className="cc-nav-actions">
          <Link to="/plans" className="cc-btn cc-btn-ghost">
            <CreditCard size={16} aria-hidden="true" />
            <span>Planes y pagos</span>
          </Link>
          <Link to="/profiles/manage" className="cc-btn cc-btn-ghost">
            <SlidersHorizontal size={16} aria-hidden="true" />
            <span>Administrar perfiles</span>
          </Link>
          <button type="button" className="cc-btn cc-btn-ghost" onClick={handleLogout}>
            <LogOut size={16} aria-hidden="true" />
            <span>Cerrar sesión</span>
          </button>
        </div>
      </header>

      <main className="cc-profiles-stage">
        <h1>¿Quién está viendo?</h1>
        <p className="cc-profiles-sub">
          Cuenta: <strong>{account.fullName}</strong> ·{' '}
          {activeSubscription ? (
            <>
              Plan <strong>{activeSubscription.planName}</strong> ({activeProfiles.length} / {maxProfiles} perfiles
              activos)
            </>
          ) : (
            <strong className="cc-text-warn">Sin suscripción vigente</strong>
          )}
        </p>

        {!activeSubscription && (
          <div className="cc-alert cc-alert-info cc-stage-alert" role="status">
            Tu cuenta no tiene una suscripción vigente.{' '}
            <Link to="/plans">Contratar o renovar un plan</Link> para acceder al catálogo y crear perfiles.
          </div>
        )}

        <div className="cc-avatar-grid">
          {activeProfiles.map((profile) => (
            <button
              key={profile.profileId}
              type="button"
              className="cc-avatar-card"
              onClick={() => handleChoose(profile)}
            >
              <span className="cc-avatar-ring">
                <img
                  src={profile.avatarUrl}
                  alt={profile.name}
                  className="cc-avatar-img"
                  width="148"
                  height="148"
                />
              </span>
              <span className="cc-avatar-name">{profile.name}</span>
              <span className="cc-age-pill">{profile.maxAgeRating}+</span>
            </button>
          ))}

          <Link to="/profiles/manage" className="cc-avatar-card cc-avatar-add">
            <span className="cc-avatar-ring cc-avatar-plus" aria-hidden="true">
              <Plus size={36} strokeWidth={1.75} />
            </span>
            <span className="cc-avatar-name">Agregar o administrar</span>
            <span className="cc-avatar-hint">
              {activeSubscription
                ? `${activeProfiles.length} / ${maxProfiles} activos`
                : 'Requiere suscripción vigente'}
            </span>
          </Link>
        </div>
      </main>
    </div>
  );
}
