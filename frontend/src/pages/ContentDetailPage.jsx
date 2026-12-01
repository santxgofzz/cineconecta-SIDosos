import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Bookmark, BookmarkCheck, Play } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { Navbar } from '../components/Navbar';
import {
  addToMyList,
  getCatalogDetail,
  getMyList,
  removeFromMyList,
} from '../services/cineconectaApi';
import { applyCoverFallback, resolveCoverUrl } from '../utils/covers';

function formatType(type) {
  if (type === 'movie') return 'Película';
  if (type === 'series') return 'Serie';
  if (type === 'documentary') return 'Documental';
  return type;
}

function formatDuration(sec) {
  if (!sec) return '—';
  const hours = Math.floor(sec / 3600);
  const minutes = Math.floor((sec % 3600) / 60);
  const seconds = sec % 60;
  return [hours && `${hours} h`, minutes && `${minutes} min`, !hours && seconds && `${seconds} s`]
    .filter(Boolean).join(' ');
}

const languageNames = new Intl.DisplayNames(['es-CO'], { type: 'language', fallback: 'none' });

function formatLanguages(languages, fallback) {
  return (languages || []).map((language) => {
    try {
      const label = languageNames.of(language);
      return label ? label[0].toLocaleUpperCase('es-CO') + label.slice(1) : language;
    } catch {
      return language;
    }
  }).join(', ') || fallback;
}

export function ContentDetailPage() {
  const { profileId, contentId } = useParams();
  const navigate = useNavigate();
  const { refreshSession } = useAuth();
  const numericProfileId = Number(profileId);

  const [detail, setDetail] = useState(null);
  const [inMyList, setInMyList] = useState(false);
  const [loading, setLoading] = useState(true);
  const [busyList, setBusyList] = useState(false);
  const [error, setError] = useState(null);
  const pendingDetail = useRef(null);

  const loadDetail = useCallback(async ({ refresh = false } = {}) => {
    pendingDetail.current?.abort();
    const request = new AbortController();
    pendingDetail.current = request;
    if (!refresh) {
      setDetail(null);
      setLoading(true);
    }
    setError(null);
    try {
      const [detailRes, listRes] = await Promise.all([
        getCatalogDetail(numericProfileId, contentId, request.signal),
        refresh ? null : getMyList(numericProfileId).catch(() => []),
      ]);
      if (request.signal.aborted) return;
      setDetail(detailRes);
      if (listRes) setInMyList(listRes.some((entry) => entry.contentId === contentId));
    } catch (err) {
      if (request.signal.aborted) return;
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
      if (!request.signal.aborted) {
        if (err.status !== 503) setDetail(null);
        setError({ status: err.status, code: err.code, message: err.message });
      }
    } finally {
      if (!request.signal.aborted) {
        pendingDetail.current = null;
        setLoading(false);
      }
    }
  }, [numericProfileId, contentId, navigate, refreshSession]);

  useEffect(() => {
    loadDetail();
    const refresh = () => {
      if (!pendingDetail.current) loadDetail({ refresh: true });
    };
    window.addEventListener('focus', refresh);
    return () => {
      pendingDetail.current?.abort();
      window.removeEventListener('focus', refresh);
    };
  }, [loadDetail]);

  const handleToggleMyList = async () => {
    if (busyList) return;
    setBusyList(true);
    try {
      if (inMyList) {
        await removeFromMyList(numericProfileId, contentId);
        setInMyList(false);
      } else {
        await addToMyList(numericProfileId, contentId);
        setInMyList(true);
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
      setBusyList(false);
    }
  };

  return (
    <>
      <Navbar />
      <main className="cc-main cc-container cc-manage-main">
        <div className="cc-manage-topbar">
          <Link to={`/profiles/${numericProfileId}/catalog`} className="cc-btn cc-btn-ghost">
            <ArrowLeft size={16} aria-hidden="true" />
            <span>Volver al catálogo</span>
          </Link>
        </div>

        {loading && (
          <p className="cc-loading-inline" role="status" aria-live="polite">
            Cargando detalle del contenido…
          </p>
        )}

        {error && (
          <div className="cc-alert cc-alert-error" role="alert">
            <p>
              <strong>No se puede mostrar este contenido:</strong> {error.message}
            </p>
            {(error.code === 'AGE_RATING_EXCEEDED' || error.code === 'CONTENT_NOT_FOUND') && (
              <p className="cc-inline-hint">
                El título puede estar retirado o superar la clasificación de edad permitida para el perfil actual.
              </p>
            )}
            {error.code === 'SUBSCRIPTION_REQUIRED' && (
              <p className="cc-inline-hint">
                <Link to="/plans">Contratar o renovar tu suscripción</Link> para acceder al catálogo.
              </p>
            )}
            {(error.code === 'PROFILE_INACTIVE' || error.code === 'PROFILE_NOT_ALLOWED') && (
              <p className="cc-inline-hint">
                <Link to="/profiles">Seleccionar un perfil activo</Link>.
              </p>
            )}
            {error.status === 503 && (
              <button type="button" className="cc-btn cc-btn-ghost cc-btn-compact" onClick={() => loadDetail()}>
                Reintentar
              </button>
            )}
          </div>
        )}

        {detail && !loading && (
          <>
            <section className="cc-detail-hero">
              <div className="cc-detail-poster-col">
                <img
                  src={resolveCoverUrl(detail.content.id, detail.content.coverUrl, true)}
                  alt={detail.content.title}
                  referrerPolicy="no-referrer"
                  className="cc-detail-poster"
                  onError={(e) => applyCoverFallback(e, detail.content.id, true)}
                />
              </div>

              <div className="cc-detail-info">
                <div className="cc-detail-meta">
                  <span className="cc-badge-type">{formatType(detail.content.type)}</span>
                  <span className="cc-age-pill">
                    {detail.content.ageRating === 0 ? 'Todo público' : `${detail.content.ageRating}+`}
                  </span>
                  <span className="cc-muted-text">{detail.content.releaseYear}</span>
                  {detail.durationSeconds > 0 && (
                    <span className="cc-muted-text">{formatDuration(detail.durationSeconds)}</span>
                  )}
                  {detail.seasons?.length > 0 && (
                    <span className="cc-muted-text">
                      {detail.seasons.length === 1 ? '1 temporada' : `${detail.seasons.length} temporadas`}
                    </span>
                  )}
                </div>

                <h1>{detail.content.title}</h1>
                <p className="cc-detail-synopsis">{detail.synopsis}</p>

                <div className="cc-detail-actions">
                  {detail.content.type !== 'series' && (
                    <Link
                      to={`/profiles/${numericProfileId}/player?contentId=${encodeURIComponent(detail.content.id)}`}
                      className="cc-btn cc-btn-primary"
                    >
                      <Play size={16} aria-hidden="true" />
                      <span>Reproducir</span>
                    </Link>
                  )}
                  <button
                    type="button"
                    className="cc-btn cc-btn-ghost"
                    disabled={busyList}
                    aria-pressed={inMyList}
                    onClick={handleToggleMyList}
                  >
                    {inMyList ? (
                      <>
                        <BookmarkCheck size={16} aria-hidden="true" />
                        <span>Quitar de Mi lista</span>
                      </>
                    ) : (
                      <>
                        <Bookmark size={16} aria-hidden="true" />
                        <span>Agregar a Mi lista</span>
                      </>
                    )}
                  </button>
                </div>

                <dl className="cc-meta-dl">
                  <div>
                    <dt>Géneros</dt>
                    <dd>{(detail.content.genres || []).join(', ') || '—'}</dd>
                  </div>
                  <div>
                    <dt>Países</dt>
                    <dd>{(detail.countries || []).join(', ') || '—'}</dd>
                  </div>
                  <div>
                    <dt>Audio</dt>
                    <dd>{formatLanguages(detail.audioLanguages, 'Sin información')}</dd>
                  </div>
                  <div>
                    <dt>Subtítulos</dt>
                    <dd>{formatLanguages(detail.subtitleLanguages, 'Sin subtítulos')}</dd>
                  </div>
                  {detail.director && (
                    <div>
                      <dt>Dirección</dt>
                      <dd>{detail.director}</dd>
                    </div>
                  )}
                  {detail.cast?.length > 0 && (
                    <div>
                      <dt>Reparto</dt>
                      <dd>
                        {detail.cast
                          .map((c) => (c.character ? `${c.name} (${c.character})` : c.name))
                          .join(', ')}
                      </dd>
                    </div>
                  )}
                  {detail.topics?.length > 0 && (
                    <div>
                      <dt>Temas</dt>
                      <dd>{detail.topics.join(', ')}</dd>
                    </div>
                  )}
                  {detail.interviewees?.length > 0 && (
                    <div>
                      <dt>Entrevistados</dt>
                      <dd>{detail.interviewees.join(', ')}</dd>
                    </div>
                  )}
                  {detail.sources?.length > 0 && (
                    <div>
                      <dt>Fuentes</dt>
                      <dd>{detail.sources.join(', ')}</dd>
                    </div>
                  )}
                </dl>
              </div>
            </section>

            {detail.seasons?.length > 0 && (
              <section className="cc-section" aria-labelledby="seasons-heading">
                <h2 id="seasons-heading" className="cc-section-title">
                  Temporadas y episodios
                </h2>
                <div className="cc-seasons-list">
                  {detail.seasons.map((season) => (
                    <article key={season.number} className="cc-season-card">
                      <h3>Temporada {season.number}</h3>
                      {season.description && <p className="cc-muted-text">{season.description}</p>}
                      <ol className="cc-episodes-list">
                        {(season.episodes || []).map((ep) => (
                          <li key={ep.id} className="cc-episode-row">
                            <div>
                              <strong>
                                {ep.number}. {ep.title}
                              </strong>
                              <p className="cc-muted-text">{ep.synopsis}</p>
                              <span className="cc-muted-text">{formatDuration(ep.durationSeconds)}</span>
                            </div>
                            <Link
                              to={`/profiles/${numericProfileId}/player?contentId=${encodeURIComponent(detail.content.id)}&episodeId=${encodeURIComponent(ep.id)}`}
                              className="cc-btn cc-btn-primary cc-btn-compact"
                            >
                              <Play size={14} aria-hidden="true" />
                              <span>Reproducir</span>
                            </Link>
                          </li>
                        ))}
                      </ol>
                    </article>
                  ))}
                </div>
              </section>
            )}
          </>
        )}
      </main>
    </>
  );
}
