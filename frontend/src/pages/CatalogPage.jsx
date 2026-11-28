import { useCallback, useEffect, useId, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { Bookmark, BookmarkCheck, Play, RefreshCw, Search } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { Navbar } from '../components/Navbar';
import {
  addToMyList,
  getContinueWatching,
  getMyList,
  removeFromMyList,
  searchCatalog,
} from '../services/cineconectaApi';
import { applyCoverFallback, resolveCoverUrl } from '../utils/covers';

function formatType(type) {
  if (type === 'movie') return 'Película';
  if (type === 'series') return 'Serie';
  if (type === 'documentary') return 'Documental';
  return type;
}

function formatDuration(sec) {
  const s = Math.max(0, Number(sec || 0));
  const m = Math.floor(s / 60);
  const r = s % 60;
  return `${m}:${String(r).padStart(2, '0')}`;
}

function readFiltersFromParams(params) {
  return {
    q: params.get('q') || '',
    type: (params.get('type') || '').toLowerCase(),
    genre: params.get('genre') || '',
    language: params.get('language') || '',
    year: params.get('year') || '',
    page: Math.max(0, Number(params.get('page') || 0) || 0),
  };
}

export function CatalogPage() {
  const { profileId } = useParams();
  const [searchParams, setSearchParams] = useSearchParams();
  const navigate = useNavigate();
  const { profiles, activeProfile, selectProfile, refreshSession } = useAuth();

  const qId = useId();
  const typeId = useId();
  const genreId = useId();
  const langId = useId();
  const yearId = useId();

  const applied = readFiltersFromParams(searchParams);
  const [filters, setFilters] = useState({
    q: applied.q,
    type: applied.type,
    genre: applied.genre,
    language: applied.language,
    year: applied.year,
  });

  useEffect(() => {
    setFilters({
      q: applied.q,
      type: applied.type,
      genre: applied.genre,
      language: applied.language,
      year: applied.year,
    });
  }, [applied.q, applied.type, applied.genre, applied.language, applied.year]);

  const [results, setResults] = useState(null);
  const [continueItems, setContinueItems] = useState([]);
  const [myListIds, setMyListIds] = useState(new Set());
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [busyContentId, setBusyContentId] = useState(null);

  const numericProfileId = Number(profileId);
  const currentProfile = profiles.find((p) => p.profileId === numericProfileId) || activeProfile;

  useEffect(() => {
    const matched = profiles.find((p) => p.profileId === numericProfileId && p.active);
    if (matched && activeProfile?.profileId !== matched.profileId) {
      selectProfile(matched);
    }
  }, [profiles, numericProfileId, activeProfile, selectProfile]);

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [catalogRes, continueRes, listRes] = await Promise.all([
        searchCatalog(numericProfileId, { ...applied, size: 12 }),
        getContinueWatching(numericProfileId, 6).catch(() => []),
        getMyList(numericProfileId).catch(() => []),
      ]);
      setResults(catalogRes);
      setContinueItems(continueRes || []);
      setMyListIds(new Set((listRes || []).map((item) => item.contentId)));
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
  }, [
    numericProfileId,
    applied.q,
    applied.type,
    applied.genre,
    applied.language,
    applied.year,
    applied.page,
    navigate,
    refreshSession,
  ]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const pushFiltersToUrl = (nextFilters, nextPage = 0) => {
    const next = new URLSearchParams();
    if (nextFilters.q?.trim()) next.set('q', nextFilters.q.trim());
    if (nextFilters.type) next.set('type', nextFilters.type);
    if (nextFilters.genre?.trim()) next.set('genre', nextFilters.genre.trim());
    if (nextFilters.language?.trim()) next.set('language', nextFilters.language.trim());
    if (nextFilters.year?.trim()) next.set('year', nextFilters.year.trim());
    if (nextPage > 0) next.set('page', String(nextPage));
    setSearchParams(next);
  };

  const handleFilterSubmit = (e) => {
    e.preventDefault();
    pushFiltersToUrl(filters, 0);
  };

  const handleReset = () => {
    const empty = { q: '', type: '', genre: '', language: '', year: '' };
    setFilters(empty);
    setSearchParams(new URLSearchParams());
  };

  const toggleMyList = async (contentId) => {
    if (busyContentId) return;
    setBusyContentId(contentId);
    try {
      if (myListIds.has(contentId)) {
        await removeFromMyList(numericProfileId, contentId);
        setMyListIds((prev) => {
          const next = new Set(prev);
          next.delete(contentId);
          return next;
        });
      } else {
        await addToMyList(numericProfileId, contentId);
        setMyListIds((prev) => new Set(prev).add(contentId));
      }
    } catch (err) {
      if (
        err.status === 403 &&
        ['PROFILE_INACTIVE', 'PROFILE_NOT_ALLOWED', 'SUBSCRIPTION_REQUIRED'].includes(err.code)
      ) {
        await refreshSession();
      }
      setError({ status: err.status, code: err.code, message: err.message });
    } finally {
      setBusyContentId(null);
    }
  };

  return (
    <>
      <Navbar />
      <main className="cc-main cc-container cc-manage-main">
        <div className="cc-manage-topbar">
          <div>
            <h1>Catálogo CineConecta</h1>
            <p className="cc-profiles-sub">
              {currentProfile ? (
                <>
                  Perfil activo: <strong>{currentProfile.name}</strong> · Clasificación máxima{' '}
                  <strong>{currentProfile.maxAgeRating}+</strong>
                </>
              ) : (
                <>Perfil #{numericProfileId}</>
              )}
            </p>
          </div>
          <div className="cc-nav-actions">
            <Link to="/mi-lista" className="cc-btn cc-btn-ghost">
              Mi lista
            </Link>
            <Link to={`/profiles/${numericProfileId}/activity`} className="cc-btn cc-btn-ghost">
              Mi actividad
            </Link>
            <button
              type="button"
              className="cc-btn cc-btn-ghost"
              onClick={async () => {
                await refreshSession();
                await loadAll();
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
            {error.code === 'SUBSCRIPTION_REQUIRED' && (
              <p className="cc-inline-hint">
                Tu suscripción venció o no tienes una vigente.{' '}
                <Link to="/plans">Renovar o contratar un plan</Link>.
              </p>
            )}
            {(error.code === 'PROFILE_INACTIVE' || error.code === 'PROFILE_NOT_ALLOWED') && (
              <p className="cc-inline-hint">
                Este perfil está desactivado o no pertenece a tu cuenta.{' '}
                <Link to="/profiles">Seleccionar un perfil activo</Link>.
              </p>
            )}
            {error.status === 503 && (
              <p className="cc-inline-hint">
                <button type="button" className="cc-btn cc-btn-ghost cc-btn-compact" onClick={loadAll}>
                  Reintentar
                </button>
              </p>
            )}
          </div>
        )}

        {continueItems.length > 0 && !error && (
          <section className="cc-section" aria-labelledby="continue-heading">
            <div className="cc-section-head">
              <h2 id="continue-heading" className="cc-section-title">
                Continuar viendo
              </h2>
              <Link to={`/profiles/${numericProfileId}/activity`} className="cc-link-subtle">
                Ver toda mi actividad
              </Link>
            </div>
            <div className="cc-continue-grid">
              {continueItems.map((item) => {
                const playerUrl = item.episodeId
                  ? `/profiles/${numericProfileId}/player?contentId=${encodeURIComponent(item.contentId)}&episodeId=${encodeURIComponent(item.episodeId)}`
                  : `/profiles/${numericProfileId}/player?contentId=${encodeURIComponent(item.contentId)}`;
                return (
                  <article key={item.unitKey} className="cc-continue-card">
                    <div className="cc-continue-meta">
                      <span className="cc-badge-type">{formatType(item.contentType)}</span>
                      <span className="cc-muted-text">{item.percent}%</span>
                    </div>
                    <h3>{item.title}</h3>
                    {item.episodeId && <p className="cc-muted-text">Episodio: {item.unitTitle}</p>}
                    <progress
                      className="cc-progress"
                      value={item.percent}
                      max={100}
                      aria-label={`Avance de ${item.title}: ${item.percent}%`}
                    />
                    <div className="cc-continue-footer">
                      <span className="cc-muted-text">
                        {formatDuration(item.positionSeconds)} / {formatDuration(item.durationSeconds)}
                      </span>
                      <Link to={playerUrl} className="cc-btn cc-btn-primary cc-btn-compact">
                        <Play size={14} aria-hidden="true" />
                        <span>Reanudar</span>
                      </Link>
                    </div>
                  </article>
                );
              })}
            </div>
          </section>
        )}

        <search>
          <form className="cc-filter-bar" onSubmit={handleFilterSubmit} aria-label="Filtrar catálogo">
            <div className="cc-filter-grid">
              <div className="cc-field">
                <label htmlFor={qId}>Buscar por título</label>
                <input
                  id={qId}
                  name="q"
                  type="search"
                  autoCorrect="off"
                  autoCapitalize="none"
                  spellCheck={false}
                  placeholder="Ej. Matrix, Tierra…"
                  value={filters.q}
                  onChange={(e) => setFilters((prev) => ({ ...prev, q: e.target.value }))}
                />
              </div>

              <div className="cc-field">
                <label htmlFor={typeId}>Tipo</label>
                <select
                  id={typeId}
                  name="type"
                  value={filters.type}
                  onChange={(e) => setFilters((prev) => ({ ...prev, type: e.target.value }))}
                >
                  <option value="">Todos</option>
                  <option value="movie">Películas</option>
                  <option value="series">Series</option>
                  <option value="documentary">Documentales</option>
                </select>
              </div>

              <div className="cc-field">
                <label htmlFor={genreId}>Género</label>
                <input
                  id={genreId}
                  name="genre"
                  type="text"
                  placeholder="Ej. Drama, Sci-Fi"
                  value={filters.genre}
                  onChange={(e) => setFilters((prev) => ({ ...prev, genre: e.target.value }))}
                />
              </div>

              <div className="cc-field">
                <label htmlFor={langId}>Idioma</label>
                <input
                  id={langId}
                  name="language"
                  type="text"
                  placeholder="Ej. es, en"
                  value={filters.language}
                  onChange={(e) => setFilters((prev) => ({ ...prev, language: e.target.value }))}
                />
              </div>

              <div className="cc-field">
                <label htmlFor={yearId}>Año</label>
                <input
                  id={yearId}
                  name="year"
                  type="text"
                  inputMode="numeric"
                  pattern="\d{4}"
                  placeholder="2024"
                  value={filters.year}
                  onChange={(e) => setFilters((prev) => ({ ...prev, year: e.target.value }))}
                />
              </div>

              <div className="cc-filter-actions">
                <button type="submit" className="cc-btn cc-btn-primary">
                  <Search size={15} aria-hidden="true" />
                  <span>Buscar</span>
                </button>
                <button type="button" className="cc-btn cc-btn-ghost" onClick={handleReset}>
                  Limpiar
                </button>
              </div>
            </div>
          </form>
        </search>

        {loading ? (
          <p className="cc-loading-inline" role="status" aria-live="polite">
            Cargando catálogo desde MongoDB…
          </p>
        ) : results && !error ? (
          <section className="cc-section" aria-label="Resultados del catálogo">
            <p className="cc-muted-text cc-results-summary">
              {results.totalElements} {results.totalElements === 1 ? 'título disponible' : 'títulos disponibles'} para
              tu perfil.
            </p>

            {results.items.length === 0 ? (
              <p className="cc-alert cc-alert-info" role="status">
                No se encontraron contenidos publicados con esos filtros para tu clasificación de edad.
              </p>
            ) : (
              <div className="cc-catalog-grid">
                {results.items.map((item) => {
                  const inList = myListIds.has(item.id);
                  return (
                    <article key={item.id} className="cc-catalog-card">
                      <Link
                        to={`/profiles/${numericProfileId}/catalog/${encodeURIComponent(item.id)}`}
                        className="cc-catalog-poster-link"
                      >
                        <img
                          src={resolveCoverUrl(item.id, item.coverUrl)}
                          alt={item.title}
                          loading="lazy"
                          referrerPolicy="no-referrer"
                          className="cc-catalog-poster"
                          onError={(e) => applyCoverFallback(e, item.id)}
                        />
                        <span className="cc-age-pill cc-card-age">{item.ageRating}+</span>
                      </Link>
                      <div className="cc-catalog-card-body">
                        <div className="cc-continue-meta">
                          <span className="cc-badge-type">{formatType(item.type)}</span>
                          <span className="cc-muted-text">{item.releaseYear}</span>
                        </div>
                        <h3>
                          <Link to={`/profiles/${numericProfileId}/catalog/${encodeURIComponent(item.id)}`}>
                            {item.title}
                          </Link>
                        </h3>
                        <p className="cc-muted-text cc-genres-line">{(item.genres || []).join(' · ')}</p>
                        <div className="cc-card-actions-row">
                          <Link
                            to={`/profiles/${numericProfileId}/catalog/${encodeURIComponent(item.id)}`}
                            className="cc-btn cc-btn-primary cc-btn-compact"
                          >
                            Ver detalle
                          </Link>
                          <button
                            type="button"
                            className="cc-btn cc-btn-ghost cc-btn-compact"
                            disabled={busyContentId === item.id}
                            aria-pressed={inList}
                            onClick={() => toggleMyList(item.id)}
                          >
                            {inList ? (
                              <>
                                <BookmarkCheck size={14} aria-hidden="true" />
                                <span>En Mi lista</span>
                              </>
                            ) : (
                              <>
                                <Bookmark size={14} aria-hidden="true" />
                                <span>Mi lista</span>
                              </>
                            )}
                          </button>
                        </div>
                      </div>
                    </article>
                  );
                })}
              </div>
            )}

            {results.totalPages > 1 && (
              <nav className="cc-pagination" aria-label="Paginación del catálogo">
                <button
                  type="button"
                  className="cc-btn cc-btn-ghost"
                  disabled={results.page <= 0}
                  onClick={() => pushFiltersToUrl(applied, Math.max(0, results.page - 1))}
                >
                  Anterior
                </button>
                <span>
                  Página <strong>{results.page + 1}</strong> de <strong>{results.totalPages}</strong>
                </span>
                <button
                  type="button"
                  className="cc-btn cc-btn-ghost"
                  disabled={results.page + 1 >= results.totalPages}
                  onClick={() => pushFiltersToUrl(applied, results.page + 1)}
                >
                  Siguiente
                </button>
              </nav>
            )}
          </section>
        ) : null}
      </main>
    </>
  );
}
