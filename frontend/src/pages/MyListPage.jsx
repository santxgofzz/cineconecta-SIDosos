import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { BookmarkX, Film, Play, RefreshCw, Trash2 } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { Navbar } from '../components/Navbar';
import { getMyList, removeFromMyList, searchCatalog } from '../services/cineconectaApi';
import { applyCoverFallback, resolveCoverUrl } from '../utils/covers';

function formatType(type) {
  if (type === 'movie') return 'Película';
  if (type === 'series') return 'Serie';
  if (type === 'documentary') return 'Documental';
  return type || 'Contenido';
}

function formatDate(iso) {
  if (!iso) return '—';
  return new Date(iso).toLocaleDateString('es-CO', {
    timeZone: 'America/Bogota',
    year: 'numeric',
    month: 'short',
    day: '2-digit',
  });
}

export function MyListPage() {
  const { profileId } = useParams();
  const navigate = useNavigate();
  const { profiles, activeProfile, selectProfile, refreshSession } = useAuth();

  const targetProfileId = profileId ? Number(profileId) : activeProfile?.profileId ?? null;
  const currentProfile = profiles.find((p) => p.profileId === targetProfileId) || activeProfile;

  const [items, setItems] = useState([]);
  const [catalogById, setCatalogById] = useState(new Map());
  const [catalogExhaustive, setCatalogExhaustive] = useState(false);
  const [loading, setLoading] = useState(Boolean(targetProfileId));
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (profileId && profiles.length > 0) {
      const matched = profiles.find((p) => p.profileId === Number(profileId) && p.active);
      if (matched && activeProfile?.profileId !== matched.profileId) {
        selectProfile(matched);
      }
    }
  }, [profileId, profiles, activeProfile, selectProfile]);

  const loadList = useCallback(async () => {
    if (!targetProfileId) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const [listRes, catalogRes] = await Promise.all([
        getMyList(targetProfileId),
        searchCatalog(targetProfileId, { size: 100, page: 0 }).catch(() => null),
      ]);
      const map = new Map();
      for (const c of catalogRes?.items || []) {
        map.set(c.id, c);
      }
      setItems(listRes || []);
      setCatalogById(map);
      setCatalogExhaustive(Boolean(catalogRes && catalogRes.totalPages <= 1));
    } catch (err) {
      if (err.status === 401) {
        navigate('/login', { replace: true });
        return;
      }
      if (
        err.status === 403 &&
        ['PROFILE_INACTIVE', 'PROFILE_NOT_ALLOWED', 'SUBSCRIPTION_REQUIRED'].includes(err.code)
      ) {
        await refreshSession();
      }
      setError({ status: err.status, code: err.code, message: err.message });
    } finally {
      setLoading(false);
    }
  }, [targetProfileId, navigate, refreshSession]);

  useEffect(() => {
    loadList();
  }, [loadList]);

  const handleRemove = async (contentId) => {
    if (!targetProfileId || busyId) return;
    setBusyId(contentId);
    setError(null);
    try {
      await removeFromMyList(targetProfileId, contentId);
      setItems((prev) => prev.filter((item) => item.contentId !== contentId));
    } catch (err) {
      setError({ status: err.status, code: err.code, message: err.message });
    } finally {
      setBusyId(null);
    }
  };

  if (!targetProfileId) {
    return (
      <>
        <Navbar />
        <main className="cc-main cc-container cc-manage-main">
          <div className="cc-manage-topbar">
            <h1>Mi lista</h1>
          </div>
          <section className="cc-alert cc-alert-info" role="status">
            <p>
              Selecciona un perfil activo para consultar y administrar su lista personal.
            </p>
            <Link to="/profiles" className="cc-btn cc-btn-primary">
              Seleccionar perfil
            </Link>
          </section>
        </main>
      </>
    );
  }

  return (
    <>
      <Navbar />
      <main className="cc-main cc-container cc-manage-main">
        <div className="cc-manage-topbar">
          <div>
            <h1>Mi lista</h1>
            <p className="cc-profiles-sub">
              {currentProfile ? (
                <>
                  Perfil: <strong>{currentProfile.name}</strong> · Clasificación máxima{' '}
                  <strong>{currentProfile.maxAgeRating}+</strong> · {items.length}{' '}
                  {items.length === 1 ? 'título guardado' : 'títulos guardados'}
                </>
              ) : (
                `Perfil #${targetProfileId} · ${items.length} guardados`
              )}
            </p>
          </div>
          <div className="cc-nav-actions">
            <Link to={`/profiles/${targetProfileId}/catalog`} className="cc-btn cc-btn-primary">
              <Film size={16} aria-hidden="true" />
              <span>Explorar catálogo</span>
            </Link>
            <button
              type="button"
              className="cc-btn cc-btn-ghost"
              onClick={async () => {
                await refreshSession();
                await loadList();
              }}
            >
              <RefreshCw size={15} aria-hidden="true" />
              <span>Sincronizar</span>
            </button>
          </div>
        </div>

        {error && (
          <div className="cc-alert cc-alert-error" role="alert">
            <p>
              <strong>Error:</strong> {error.message}
            </p>
            {(error.code === 'PROFILE_INACTIVE' || error.code === 'PROFILE_NOT_ALLOWED') && (
              <p className="cc-inline-hint">
                <Link to="/profiles">Seleccionar un perfil activo</Link>.
              </p>
            )}
            {error.code === 'SUBSCRIPTION_REQUIRED' && (
              <p className="cc-inline-hint">
                <Link to="/plans">Contratar o renovar plan</Link>.
              </p>
            )}
            {error.status === 503 && (
              <button type="button" className="cc-btn cc-btn-ghost cc-btn-compact" onClick={loadList}>
                Reintentar
              </button>
            )}
          </div>
        )}

        {loading ? (
          <p className="cc-loading-inline" role="status" aria-live="polite">
            Cargando Mi lista…
          </p>
        ) : !error && items.length === 0 ? (
          <section className="cc-empty-state" role="status">
            <BookmarkX size={34} aria-hidden="true" />
            <h2>Tu lista está vacía</h2>
            <p className="cc-muted-text">
              Guarda películas, series o documentales desde el catálogo para tenerlos siempre a mano en este perfil.
            </p>
            <Link to={`/profiles/${targetProfileId}/catalog`} className="cc-btn cc-btn-primary">
              Ir al catálogo
            </Link>
          </section>
        ) : (
          <section className="cc-catalog-grid" aria-label="Títulos en Mi lista">
            {items.map((entry) => {
              const catalogMeta = catalogById.get(entry.contentId);
              const ageRestricted = Boolean(entry.available && catalogExhaustive && !catalogMeta);
              const playable = entry.available && !ageRestricted;
              const statusLabel = !entry.available
                ? entry.availability === 'RETIRED'
                  ? 'Retirado'
                  : 'No disponible'
                : ageRestricted
                  ? `Restringido (${currentProfile?.maxAgeRating ?? 0}+)`
                  : 'Disponible';

              return (
                <article key={entry.contentId} className="cc-catalog-card">
                  <div className="cc-catalog-poster-link">
                    <img
                      src={resolveCoverUrl(entry.contentId, entry.coverUrl || catalogMeta?.coverUrl)}
                      alt={entry.title || entry.contentId}
                      loading="lazy"
                      referrerPolicy="no-referrer"
                      className={`cc-catalog-poster ${playable ? '' : 'is-dimmed'}`}
                      onError={(e) => applyCoverFallback(e, entry.contentId)}
                    />
                    {(entry.ageRating ?? catalogMeta?.ageRating) != null && (
                      <span className="cc-age-pill cc-card-age">{entry.ageRating ?? catalogMeta.ageRating}+</span>
                    )}
                  </div>

                  <div className="cc-catalog-card-body">
                    <div className="cc-continue-meta">
                      <span className="cc-badge-type">{formatType(entry.type)}</span>
                      <span className={`cc-state-pill ${playable ? 'is-active' : 'is-off'}`}>{statusLabel}</span>
                    </div>

                    <h3>
                      {playable ? (
                        <Link to={`/profiles/${targetProfileId}/catalog/${encodeURIComponent(entry.contentId)}`}>
                          {entry.title || entry.contentId}
                        </Link>
                      ) : (
                        <span>{entry.title || entry.contentId}</span>
                      )}
                    </h3>

                    <p className="cc-muted-text">Agregado el {formatDate(entry.addedAt)}</p>

                    {!playable && (
                      <p className="cc-inline-hint">
                        {ageRestricted
                          ? 'Este título supera la clasificación actual de este perfil y no puede reproducirse.'
                          : 'Este contenido fue retirado del catálogo y no puede reproducirse.'}
                      </p>
                    )}

                    <div className="cc-card-actions-row">
                      {playable && (
                        <>
                          <Link
                            to={`/profiles/${targetProfileId}/catalog/${encodeURIComponent(entry.contentId)}`}
                            className="cc-btn cc-btn-ghost cc-btn-compact"
                          >
                            Ver detalle
                          </Link>
                          {entry.type !== 'series' && (
                            <Link
                              to={`/profiles/${targetProfileId}/player?contentId=${encodeURIComponent(entry.contentId)}`}
                              className="cc-btn cc-btn-primary cc-btn-compact"
                            >
                              <Play size={14} aria-hidden="true" />
                              <span>Reproducir</span>
                            </Link>
                          )}
                        </>
                      )}
                      <button
                        type="button"
                        className="cc-btn cc-btn-ghost cc-btn-compact"
                        disabled={busyId === entry.contentId}
                        onClick={() => handleRemove(entry.contentId)}
                      >
                        <Trash2 size={14} aria-hidden="true" />
                        <span>{busyId === entry.contentId ? 'Quitando…' : 'Quitar'}</span>
                      </button>
                    </div>
                  </div>
                </article>
              );
            })}
          </section>
        )}
      </main>
    </>
  );
}
