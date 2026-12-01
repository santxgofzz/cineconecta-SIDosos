import { useCallback, useEffect, useId, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Play, Trash2 } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { Navbar } from '../components/Navbar';
import {
  getContinueWatching,
  getMyList,
  getViewingHistory,
  removeFromMyList,
} from '../services/cineconectaApi';

function formatType(type) {
  if (type === 'movie') return 'Película';
  if (type === 'series') return 'Serie';
  if (type === 'documentary') return 'Documental';
  return type || '—';
}

function formatDuration(sec) {
  const s = Math.max(0, Number(sec || 0));
  const m = Math.floor(s / 60);
  const r = s % 60;
  return `${m}:${String(r).padStart(2, '0')}`;
}

function formatDate(iso) {
  if (!iso) return '—';
  return new Date(iso).toLocaleString('es-CO', {
    timeZone: 'America/Bogota',
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function ActivityPage() {
  const { profileId } = useParams();
  const navigate = useNavigate();
  const { refreshSession } = useAuth();
  const numericProfileId = Number(profileId);
  const historyCaptionId = useId();

  const [continueItems, setContinueItems] = useState([]);
  const [myList, setMyList] = useState([]);
  const [historyPage, setHistoryPage] = useState({ items: [], page: 0, totalItems: 0, totalPages: 0 });
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [cw, ml, hist] = await Promise.all([
        getContinueWatching(numericProfileId, 12),
        getMyList(numericProfileId),
        getViewingHistory(numericProfileId, page, 10),
      ]);
      setContinueItems(cw || []);
      setMyList(ml || []);
      setHistoryPage(hist || { items: [], page: 0, totalItems: 0, totalPages: 0 });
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
  }, [numericProfileId, page, navigate, refreshSession]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleRemoveFromList = async (contentId) => {
    try {
      await removeFromMyList(numericProfileId, contentId);
      setMyList((prev) => prev.filter((item) => item.contentId !== contentId));
    } catch (err) {
      setError({ status: err.status, code: err.code, message: err.message });
    }
  };

  return (
    <>
      <Navbar />
      <main className="cc-main cc-container cc-manage-main">
        <div className="cc-manage-topbar">
          <div>
            <h1>Mi actividad</h1>
            <p className="cc-profiles-sub">Retoma donde quedaste, consulta tu lista y revisa lo que has visto.</p>
          </div>
          <div className="cc-nav-actions">
            <Link to="/mi-lista" className="cc-btn cc-btn-ghost">
              Abrir Mi lista
            </Link>
            <Link to={`/profiles/${numericProfileId}/catalog`} className="cc-btn cc-btn-ghost">
              <ArrowLeft size={16} aria-hidden="true" />
              <span>Volver al catálogo</span>
            </Link>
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
            {error.status === 503 && (
              <button type="button" className="cc-btn cc-btn-ghost cc-btn-compact" onClick={loadData}>
                Reintentar
              </button>
            )}
          </div>
        )}

        {loading ? (
          <p className="cc-loading-inline" role="status" aria-live="polite">
            Cargando actividad del perfil…
          </p>
        ) : (
          <>
            <section className="cc-section" aria-labelledby="cw-heading">
              <h2 id="cw-heading" className="cc-section-title">
                Continuar viendo ({continueItems.length})
              </h2>
              {continueItems.length === 0 ? (
                <p className="cc-muted-text">No tienes reproducciones pendientes en este momento.</p>
              ) : (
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
                          aria-label={`Progreso de ${item.title}: ${item.percent}%`}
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
              )}
            </section>

            <section className="cc-section" aria-labelledby="ml-heading">
              <div className="cc-section-head">
                <h2 id="ml-heading" className="cc-section-title">
                  Mi lista ({myList.length})
                </h2>
                <Link to="/mi-lista" className="cc-link-subtle">
                  Ir a vista completa de Mi lista
                </Link>
              </div>
              {myList.length === 0 ? (
                <p className="cc-muted-text">Aún no has guardado títulos en Mi lista.</p>
              ) : (
                <div className="cc-continue-grid">
                  {myList.map((entry) => (
                    <article key={entry.contentId} className="cc-continue-card">
                      <div className="cc-continue-meta">
                        <span className="cc-badge-type">{formatType(entry.type)}</span>
                        <span className={`cc-state-pill ${entry.available ? 'is-active' : 'is-off'}`}>
                          {entry.available
                            ? 'Disponible'
                            : entry.availability === 'RETIRED'
                              ? 'Retirado'
                              : 'No disponible'}
                        </span>
                      </div>
                      <h3>{entry.title || entry.contentId}</h3>
                      <p className="cc-muted-text">Agregado: {formatDate(entry.addedAt)}</p>
                      <div className="cc-card-actions-row">
                        {entry.available && (
                          <Link
                            to={`/profiles/${numericProfileId}/catalog/${encodeURIComponent(entry.contentId)}`}
                            className="cc-btn cc-btn-primary cc-btn-compact"
                          >
                            Ver detalle
                          </Link>
                        )}
                        <button
                          type="button"
                          className="cc-btn cc-btn-ghost cc-btn-compact"
                          onClick={() => handleRemoveFromList(entry.contentId)}
                        >
                          <Trash2 size={14} aria-hidden="true" />
                          <span>Quitar</span>
                        </button>
                      </div>
                    </article>
                  ))}
                </div>
              )}
            </section>

            <section className="cc-section" aria-labelledby={historyCaptionId}>
              <h2 id={historyCaptionId} className="cc-section-title">
                Historial de sesiones ({historyPage.totalItems})
              </h2>
              {historyPage.items.length === 0 ? (
                <p className="cc-muted-text">Aún no hay sesiones de reproducción registradas.</p>
              ) : (
                <>
                  <div tabIndex={0} role="region" aria-labelledby={historyCaptionId} className="cc-table-wrapper">
                    <table className="cc-data-table cc-sessions-table">
                      <caption className="visually-hidden">Historial de sesiones de visualización</caption>
                      <thead>
                        <tr>
                          <th scope="col">Título</th>
                          <th scope="col">Tipo</th>
                          <th scope="col">Inicio</th>
                          <th scope="col">Tiempo visto</th>
                          <th scope="col">Última posición</th>
                          <th scope="col">Motivo fin</th>
                          <th scope="col">Catálogo</th>
                        </tr>
                      </thead>
                      <tbody>
                        {historyPage.items.map((s) => (
                          <tr key={s.sessionId}>
                            <th scope="row">
                              {s.title || s.contentId}
                              {s.episodeId ? ` (${s.episodeId})` : ''}
                            </th>
                            <td>{formatType(s.contentType)}</td>
                            <td>{formatDate(s.startedAt)}</td>
                            <td>{formatDuration(s.watchedSeconds)}</td>
                            <td>{formatDuration(s.lastPositionSeconds)}</td>
                            <td>{s.endReason || 'En curso'}</td>
                            <td>
                              <span className={`cc-state-pill ${s.contentAvailable ? 'is-active' : 'is-off'}`}>
                                {s.contentAvailable ? 'Disponible' : 'Retirado'}
                              </span>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>

                  {historyPage.totalPages > 1 && (
                    <nav className="cc-pagination" aria-label="Paginación de historial">
                      <button
                        type="button"
                        className="cc-btn cc-btn-ghost"
                        disabled={page <= 0}
                        onClick={() => setPage((p) => Math.max(0, p - 1))}
                      >
                        Anterior
                      </button>
                      <span>
                        Página <strong>{page + 1}</strong> de <strong>{historyPage.totalPages}</strong>
                      </span>
                      <button
                        type="button"
                        className="cc-btn cc-btn-ghost"
                        disabled={page + 1 >= historyPage.totalPages}
                        onClick={() => setPage((p) => p + 1)}
                      >
                        Siguiente
                      </button>
                    </nav>
                  )}
                </>
              )}
            </section>
          </>
        )}
      </main>
    </>
  );
}
