import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, FastForward, Pause, Play, RotateCcw, Square } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { Navbar } from '../components/Navbar';
import { ApiClientError, getCatalogDetail, sendPlaybackEvent, startPlaybackSession } from '../services/cineconectaApi';
import { applyCoverFallback, resolveCoverUrl } from '../utils/covers';

const WATCH_TICK_SECONDS = 5;
const MAX_RETRY_ATTEMPTS = 3;

function formatClock(sec) {
  const s = Math.max(0, Number(sec || 0));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const r = s % 60;
  return h > 0
    ? `${h}:${String(m).padStart(2, '0')}:${String(r).padStart(2, '0')}`
    : `${m}:${String(r).padStart(2, '0')}`;
}

function formatType(type) {
  if (type === 'movie') return 'Película';
  if (type === 'series') return 'Serie';
  if (type === 'documentary') return 'Documental';
  return type || 'Contenido';
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

export function PlayerPage() {
  const { profileId } = useParams();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { refreshSession } = useAuth();

  const numericProfileId = Number(profileId);
  const contentId = searchParams.get('contentId') || '';
  const episodeId = searchParams.get('episodeId') || null;

  const [session, setSession] = useState(null);
  const [detail, setDetail] = useState(null);
  const [loading, setLoading] = useState(true);
  const [autoPlaying, setAutoPlaying] = useState(false);
  const [busy, setBusy] = useState(false);
  const [statusMessage, setStatusMessage] = useState('');
  const [error, setError] = useState(null);
  const [seekTarget, setSeekTarget] = useState(0);

  const sessionRef = useRef(null);
  const seqRef = useRef(0);
  const inFlightRef = useRef(false);
  const timerRef = useRef(null);

  const stopTimer = useCallback(() => {
    if (timerRef.current) {
      clearInterval(timerRef.current);
      timerRef.current = null;
    }
    setAutoPlaying(false);
  }, []);

  const handleAuthOrStateError = useCallback(
    async (err) => {
      if (err?.status === 401) {
        navigate('/login', { replace: true });
        return;
      }
      if (
        err?.status === 403 &&
        ['PROFILE_INACTIVE', 'PROFILE_NOT_ALLOWED', 'SUBSCRIPTION_REQUIRED'].includes(err?.code)
      ) {
        await refreshSession();
      }
    },
    [navigate, refreshSession]
  );

  const startSession = useCallback(async () => {
    stopTimer();
    if (!contentId) {
      setError({ code: 'INVALID_INPUT', message: 'Falta el parámetro contentId para iniciar la reproducción.' });
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    setStatusMessage('');
    try {
      const [started, catalogDetail] = await Promise.all([
        startPlaybackSession(numericProfileId, { contentId, episodeId }),
        getCatalogDetail(numericProfileId, contentId).catch(() => null),
      ]);
      sessionRef.current = started;
      seqRef.current = started.lastEventSeq || 0;
      setSession(started);
      setDetail(catalogDetail);
      setSeekTarget(started.positionSeconds);
      setAutoPlaying(Boolean(started.open));
      setStatusMessage(
        started.positionSeconds > 0
          ? `Reanudado desde ${formatClock(started.positionSeconds)} (guardado en MongoDB). Guardado automático activo cada ${WATCH_TICK_SECONDS} s.`
          : `Sesión iniciada desde el principio. Guardado automático activo cada ${WATCH_TICK_SECONDS} s.`
      );
    } catch (err) {
      await handleAuthOrStateError(err);
      setError({ status: err.status, code: err.code, message: err.message });
    } finally {
      setLoading(false);
    }
  }, [numericProfileId, contentId, episodeId, stopTimer, handleAuthOrStateError]);

  useEffect(() => {
    startSession();
    return () => {
      if (timerRef.current) {
        clearInterval(timerRef.current);
        timerRef.current = null;
      }
    };
  }, [startSession]);

  const sendWithRetry = useCallback(
    async (payload) => {
      const current = sessionRef.current;
      if (!current || !current.open) return null;
      const event = { seq: seqRef.current + 1, ...payload };

      for (let attempt = 1; ; attempt += 1) {
        try {
          const updated = await sendPlaybackEvent(numericProfileId, current.sessionId, event);
          seqRef.current = Math.max(seqRef.current, updated.lastEventSeq);
          sessionRef.current = updated;
          setSession(updated);
          setSeekTarget(updated.positionSeconds);
          if (!updated.open) {
            stopTimer();
          }
          return updated;
        } catch (err) {
          const transient = err instanceof ApiClientError && err.status === 503;
          if (transient && attempt < MAX_RETRY_ATTEMPTS) {
            await sleep(400 * attempt);
            continue;
          }
          throw err;
        }
      }
    },
    [numericProfileId, stopTimer]
  );

  const dispatchEvent = useCallback(
    async (payload, successText, stopAutoFirst = false) => {
      if (stopAutoFirst) {
        stopTimer();
      }
      if (!sessionRef.current?.open || inFlightRef.current) return null;
      inFlightRef.current = true;
      setBusy(true);
      setError(null);
      try {
        const updated = await sendWithRetry(payload);
        if (updated && successText) {
          setStatusMessage(
            updated.completed && payload.type === 'WATCH'
              ? '¡Alcanzaste el 90 % de la duración! Reproducción marcada como completada en MongoDB.'
              : successText
          );
        }
        return updated;
      } catch (err) {
        stopTimer();
        await handleAuthOrStateError(err);
        setError({ status: err.status, code: err.code, message: err.message });
        return null;
      } finally {
        inFlightRef.current = false;
        setBusy(false);
      }
    },
    [sendWithRetry, stopTimer, handleAuthOrStateError]
  );

  // Guardado periódico cada 5 s alineado con la tolerancia de reloj del backend (PlaybackService).
  useEffect(() => {
    if (!autoPlaying || !session?.open) {
      if (timerRef.current) {
        clearInterval(timerRef.current);
        timerRef.current = null;
      }
      return undefined;
    }

    timerRef.current = setInterval(() => {
      if (inFlightRef.current || !sessionRef.current?.open) return;
      dispatchEvent(
        { type: 'WATCH', seconds: WATCH_TICK_SECONDS },
        `Progreso guardado en MongoDB (+${WATCH_TICK_SECONDS} s reales).`
      );
    }, WATCH_TICK_SECONDS * 1000);

    return () => {
      if (timerRef.current) {
        clearInterval(timerRef.current);
        timerRef.current = null;
      }
    };
  }, [autoPlaying, session?.open, dispatchEvent]);

  const pct =
    session && session.durationSeconds > 0
      ? Math.min(100, Math.round((100 * session.positionSeconds) / session.durationSeconds))
      : 0;

  const matchedEpisode =
    episodeId && detail?.seasons
      ? detail.seasons.flatMap((s) => s.episodes || []).find((ep) => ep.id === episodeId) || null
      : null;

  const displayTitle = detail?.content?.title || session?.contentId || contentId;

  return (
    <>
      <Navbar />
      <main className="cc-main cc-container cc-manage-main">
        <div className="cc-manage-topbar">
          <div className="cc-nav-actions">
            <Link to={`/profiles/${numericProfileId}/catalog`} className="cc-btn cc-btn-ghost">
              <ArrowLeft size={16} aria-hidden="true" />
              <span>Volver al catálogo</span>
            </Link>
            {contentId && (
              <Link
                to={`/profiles/${numericProfileId}/catalog/${encodeURIComponent(contentId)}`}
                className="cc-btn cc-btn-ghost"
              >
                Ver ficha
              </Link>
            )}
          </div>
          <Link to={`/profiles/${numericProfileId}/activity`} className="cc-btn cc-btn-ghost">
            Ver Continuar viendo e historial
          </Link>
        </div>

        {loading && (
          <p className="cc-loading-inline" role="status" aria-live="polite">
            Autorizando reproducción en Oracle y MongoDB…
          </p>
        )}

        {error && (
          <div className="cc-alert cc-alert-error" role="alert">
            <p>
              <strong>Reproducción bloqueada:</strong> {error.message}
            </p>
            {error.code === 'SUBSCRIPTION_REQUIRED' && (
              <p className="cc-inline-hint">
                Tu suscripción venció. <Link to="/plans">Renovar plan</Link>.
              </p>
            )}
            {error.code === 'AGE_RATING_EXCEEDED' && (
              <p className="cc-inline-hint">
                Este contenido excede la clasificación de edad del perfil seleccionado.
              </p>
            )}
            {error.code === 'CONTENT_NOT_AVAILABLE' && (
              <p className="cc-inline-hint">
                Este contenido fue retirado del catálogo y no puede reproducirse.
              </p>
            )}
            {(error.code === 'PROFILE_INACTIVE' || error.code === 'PROFILE_NOT_ALLOWED') && (
              <p className="cc-inline-hint">
                <Link to="/profiles">Seleccionar un perfil activo</Link>.
              </p>
            )}
          </div>
        )}

        {session && !loading && (
          <section className="cc-player-card" aria-label="Reproductor simulado">
            <div className="cc-player-head">
              <div className="cc-player-title-row">
                <img
                  src={resolveCoverUrl(session.contentId, detail?.content?.coverUrl)}
                  alt=""
                  className="cc-player-thumb"
                  width="96"
                  height="54"
                  onError={(e) => applyCoverFallback(e, session.contentId)}
                />
                <div>
                  <span className="cc-badge-type">{formatType(session.contentType)}</span>
                  <h1>{displayTitle}</h1>
                  {matchedEpisode ? (
                    <p className="cc-muted-text">
                      Episodio {matchedEpisode.number}: <strong>{matchedEpisode.title}</strong>
                    </p>
                  ) : session.episodeId ? (
                    <p className="cc-muted-text">Episodio {session.episodeId}</p>
                  ) : null}
                  <p className="cc-muted-text">
                    Sesión <code>{session.sessionId}</code> · Estado:{' '}
                    <strong>
                      {session.open
                        ? autoPlaying
                          ? 'Reproduciendo (guardado cada 5 s)'
                          : 'En espera'
                        : `Cerrada (${session.endReason || 'fin'})`}
                    </strong>
                  </p>
                </div>
              </div>
              {session.completed && (
                <span className="cc-state-pill is-active">
                  <CheckCircle2 size={14} aria-hidden="true" /> Completado (≥ 90 % o finalizado)
                </span>
              )}
            </div>

            {statusMessage && (
              <p className="cc-alert cc-alert-info" role="status" aria-live="polite">
                {statusMessage}
              </p>
            )}

            <div className="cc-player-progress-block">
              <div className="cc-player-times">
                <span>
                  Posición actual: <strong>{formatClock(session.positionSeconds)}</strong>
                </span>
                <span>
                  Duración: <strong>{formatClock(session.durationSeconds)}</strong> ({pct}%)
                </span>
              </div>
              <progress
                className="cc-progress cc-progress-lg"
                value={pct}
                max={100}
                aria-label={`Progreso de reproducción de ${displayTitle}: ${pct}%`}
              />
              <p className="cc-muted-text">
                Tiempo visualizado real en esta sesión (sin saltos):{' '}
                <strong>{formatClock(session.watchedSeconds)}</strong>
              </p>
            </div>

            <div className="cc-player-controls">
              {session.open ? (
                <>
                  {!autoPlaying && (
                    <button
                      type="button"
                      className="cc-btn cc-btn-primary"
                      disabled={busy}
                      onClick={() => {
                        setAutoPlaying(true);
                        setStatusMessage(`Reproducción automática reanudada (guardando cada ${WATCH_TICK_SECONDS} s).`);
                      }}
                    >
                      <Play size={16} aria-hidden="true" />
                      <span>Reanudar guardado automático</span>
                    </button>
                  )}
                  <button
                    type="button"
                    className="cc-btn cc-btn-ghost"
                    disabled={busy}
                    onClick={() =>
                      dispatchEvent(
                        { type: 'PAUSE' },
                        'Sesión pausada y posición guardada en MongoDB.',
                        true
                      )
                    }
                  >
                    <Pause size={16} aria-hidden="true" />
                    <span>Pausar y guardar sesión</span>
                  </button>
                  <button
                    type="button"
                    className="cc-btn cc-btn-ghost"
                    disabled={busy}
                    onClick={() =>
                      dispatchEvent(
                        {
                          type: 'SEEK',
                          positionSeconds: Math.min(session.durationSeconds, session.positionSeconds + 300),
                        },
                        'Salto +5 min aplicado (no suma al tiempo visualizado).'
                      )
                    }
                  >
                    <FastForward size={16} aria-hidden="true" />
                    <span>Avanzar +5 min (salto)</span>
                  </button>
                  <button
                    type="button"
                    className="cc-btn cc-btn-primary"
                    disabled={busy}
                    onClick={() =>
                      dispatchEvent(
                        { type: 'FINISH' },
                        'Reproducción finalizada y marcada como completada en MongoDB.',
                        true
                      )
                    }
                  >
                    <Square size={15} aria-hidden="true" />
                    <span>Finalizar</span>
                  </button>
                </>
              ) : (
                <button type="button" className="cc-btn cc-btn-primary" onClick={startSession}>
                  <RotateCcw size={16} aria-hidden="true" />
                  <span>{session.completed ? 'Volver a reproducir (nueva sesión)' : 'Reanudar (nueva sesión)'}</span>
                </button>
              )}
            </div>

            {session.open && (
              <form
                className="cc-seek-form"
                onSubmit={(e) => {
                  e.preventDefault();
                  dispatchEvent(
                    { type: 'SEEK', positionSeconds: Number(seekTarget) },
                    `Salto a ${formatClock(seekTarget)} (sin sumar tiempo visto).`
                  );
                }}
              >
                <label htmlFor="seek-range">Control de avance (salto sin sumar tiempo visto)</label>
                <div className="cc-seek-row">
                  <input
                    id="seek-range"
                    type="range"
                    min={0}
                    max={Math.max(1, session.durationSeconds)}
                    value={seekTarget}
                    onChange={(e) => setSeekTarget(Number(e.target.value))}
                  />
                  <span>{formatClock(seekTarget)}</span>
                  <button type="submit" className="cc-btn cc-btn-ghost cc-btn-compact" disabled={busy}>
                    Ir a posición
                  </button>
                </div>
              </form>
            )}
          </section>
        )}
      </main>
    </>
  );
}
