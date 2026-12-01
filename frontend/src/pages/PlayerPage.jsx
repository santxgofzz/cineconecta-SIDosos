import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, FastForward, Pause, Play, RotateCcw, Square, Volume2, VolumeX } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { Navbar } from '../components/Navbar';
import { ApiClientError, getCatalogDetail, sendPlaybackEvent, startPlaybackSession } from '../services/cineconectaApi';
import { applyCoverFallback, resolveCoverUrl } from '../utils/covers';

const WATCH_TICK_SECONDS = 5;
const MAX_RETRY_ATTEMPTS = 3;
const DEFAULT_VIDEO_SRC = '/videos/mgm-intro.mp4';
const DEFAULT_INTRO_DURATION = 12;

function formatClock(sec) {
  const s = Math.max(0, Math.floor(Number(sec || 0)));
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
  const [muted, setMuted] = useState(false);
  const [introDuration, setIntroDuration] = useState(DEFAULT_INTRO_DURATION);
  const [visualSeconds, setVisualSeconds] = useState(0);
  const [busy, setBusy] = useState(false);
  const [statusMessage, setStatusMessage] = useState('');
  const [error, setError] = useState(null);
  const [scrubValue, setScrubValue] = useState(null);

  const sessionRef = useRef(null);
  const seqRef = useRef(0);
  const inFlightRef = useRef(false);
  const watchTimerRef = useRef(null);
  const visualTimerRef = useRef(null);
  const videoRef = useRef(null);

  const stopTimers = useCallback(() => {
    if (watchTimerRef.current) {
      clearInterval(watchTimerRef.current);
      watchTimerRef.current = null;
    }
    if (visualTimerRef.current) {
      clearInterval(visualTimerRef.current);
      visualTimerRef.current = null;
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
    stopTimers();
    sessionRef.current = null;
    setSession(null);
    if (!contentId) {
      setError({ code: 'INVALID_INPUT', message: 'No se encontró el título para reproducir.' });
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
      const clampedStart = Math.min(started.positionSeconds, Math.max(0, started.durationSeconds || 0));
      sessionRef.current = started;
      seqRef.current = started.lastEventSeq || 0;
      setSession(started);
      setDetail(catalogDetail);
      setVisualSeconds(clampedStart);
      setScrubValue(null);
      setAutoPlaying(Boolean(started.open));
      if (clampedStart > 0) {
        setStatusMessage(`Reanudado desde ${formatClock(clampedStart)}.`);
      }
    } catch (err) {
      await handleAuthOrStateError(err);
      setError({ status: err.status, code: err.code, message: err.message });
    } finally {
      setLoading(false);
    }
  }, [numericProfileId, contentId, episodeId, stopTimers, handleAuthOrStateError]);

  useEffect(() => {
    startSession();
    return () => {
      if (watchTimerRef.current) clearInterval(watchTimerRef.current);
      if (visualTimerRef.current) clearInterval(visualTimerRef.current);
    };
  }, [startSession]);

  const effectiveDuration = Math.max(1, Number(session?.durationSeconds || 0));
  const clampedVisual = Math.min(visualSeconds, effectiveDuration);
  const introLimit = Math.min(introDuration, effectiveDuration);
  const showingIntro = Boolean(session) && clampedVisual < introLimit;

  // Avance visual segundo a segundo adaptado a la duración real del título.
  useEffect(() => {
    if (!autoPlaying || !session?.open) {
      if (visualTimerRef.current) {
        clearInterval(visualTimerRef.current);
        visualTimerRef.current = null;
      }
      return undefined;
    }

    visualTimerRef.current = setInterval(() => {
      setVisualSeconds((prev) => {
        const next = Math.min(effectiveDuration, prev + 1);
        return next;
      });
    }, 1000);

    return () => {
      if (visualTimerRef.current) {
        clearInterval(visualTimerRef.current);
        visualTimerRef.current = null;
      }
    };
  }, [autoPlaying, session?.open, effectiveDuration]);

  // Sincroniza el video de intro con la línea de tiempo real; al terminar la intro (o al alcanzar la duración editada), pasa a pantalla negra.
  useEffect(() => {
    const video = videoRef.current;
    if (!video || !session) return;

    if (!showingIntro || !session.open || !autoPlaying) {
      video.pause();
      return;
    }

    if (Math.abs(video.currentTime - clampedVisual) > 1.2) {
      try {
        video.currentTime = clampedVisual;
      } catch {
        // Ignorar si aún no cargan los metadatos del video.
      }
    }

    const playPromise = video.play();
    if (playPromise && typeof playPromise.catch === 'function') {
      playPromise.catch(() => {
        video.muted = true;
        setMuted(true);
        video.play().catch(() => {});
      });
    }
  }, [showingIntro, autoPlaying, session?.open, session?.sessionId, clampedVisual]);

  const sendWithRetry = useCallback(
    async (payload) => {
      const current = sessionRef.current;
      if (!current || !current.open) return null;
      const event = { seq: seqRef.current + 1, ...payload };

      for (let attempt = 1; ; attempt += 1) {
        try {
          const updated = await sendPlaybackEvent(numericProfileId, current.sessionId, event);
          const clampedPos = Math.min(updated.positionSeconds, Math.max(0, updated.durationSeconds || 0));
          seqRef.current = Math.max(seqRef.current, updated.lastEventSeq);
          sessionRef.current = updated;
          setSession(updated);
          setVisualSeconds(clampedPos);
          setScrubValue(null);
          if (!updated.open) {
            stopTimers();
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
    [numericProfileId, stopTimers]
  );

  const dispatchEvent = useCallback(
    async (payload, successText, stopAutoFirst = false) => {
      if (stopAutoFirst) {
        stopTimers();
      }
      if (!sessionRef.current?.open || inFlightRef.current) return null;
      inFlightRef.current = true;
      setBusy(true);
      setError(null);
      try {
        const updated = await sendWithRetry(payload);
        if (updated) {
          if (updated.completed && payload.type === 'WATCH') {
            setStatusMessage('¡Título completado!');
          } else if (successText) {
            setStatusMessage(successText);
          }
        }
        return updated;
      } catch (err) {
        stopTimers();
        if (['SESSION_CLOSED', 'SESSION_CONFLICT'].includes(err.code)) {
          const closed = sessionRef.current ? { ...sessionRef.current, open: false } : null;
          sessionRef.current = closed;
          setSession(closed);
        }
        await handleAuthOrStateError(err);
        setError({ status: err.status, code: err.code, message: err.message });
        return null;
      } finally {
        inFlightRef.current = false;
        setBusy(false);
      }
    },
    [sendWithRetry, stopTimers, handleAuthOrStateError]
  );

  // Guardado periódico cada 5 s mientras el reproductor está activo.
  useEffect(() => {
    if (!autoPlaying || !session?.open) {
      if (watchTimerRef.current) {
        clearInterval(watchTimerRef.current);
        watchTimerRef.current = null;
      }
      return undefined;
    }

    watchTimerRef.current = setInterval(() => {
      if (inFlightRef.current || !sessionRef.current?.open) return;
      dispatchEvent({ type: 'WATCH', seconds: WATCH_TICK_SECONDS }, '');
    }, WATCH_TICK_SECONDS * 1000);

    return () => {
      if (watchTimerRef.current) {
        clearInterval(watchTimerRef.current);
        watchTimerRef.current = null;
      }
    };
  }, [autoPlaying, session?.open, dispatchEvent]);

  const displayPosition = scrubValue !== null ? Math.min(scrubValue, effectiveDuration) : clampedVisual;
  const pct =
    session && effectiveDuration > 0
      ? Math.min(100, Math.round((100 * displayPosition) / effectiveDuration))
      : 0;

  const commitSeek = (rawSeconds) => {
    const target = Math.min(effectiveDuration, Math.max(0, Math.round(Number(rawSeconds))));
    setVisualSeconds(target);
    setScrubValue(null);
    if (!sessionRef.current?.open) return;
    dispatchEvent({ type: 'SEEK', positionSeconds: target }, '');
  };

  const matchedEpisode =
    episodeId && detail?.seasons
      ? detail.seasons.flatMap((s) => s.episodes || []).find((ep) => ep.id === episodeId) || null
      : null;

  const displayTitle = detail?.content?.title || session?.contentId || contentId;
  const coverSrc = resolveCoverUrl(session?.contentId || contentId, detail?.content?.coverUrl);
  const videoSrc = detail?.content?.videoUrl || DEFAULT_VIDEO_SRC;

  const toggleMute = () => {
    const video = videoRef.current;
    const nextMuted = !muted;
    setMuted(nextMuted);
    if (video) {
      video.muted = nextMuted;
    }
  };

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
            Continuar viendo e historial
          </Link>
        </div>

        {loading && (
          <p className="cc-loading-inline" role="status" aria-live="polite">
            Cargando reproductor…
          </p>
        )}

        {error && (
          <div className="cc-alert cc-alert-error" role="alert">
            <p>
              <strong>No se pudo reproducir:</strong> {error.message}
            </p>
            {error.code === 'SUBSCRIPTION_REQUIRED' && (
              <p className="cc-inline-hint">
                Tu suscripción venció. <Link to="/plans">Renovar plan</Link>.
              </p>
            )}
            {error.code === 'AGE_RATING_EXCEEDED' && (
              <p className="cc-inline-hint">
                Este contenido supera la clasificación de edad del perfil seleccionado.
              </p>
            )}
            {error.code === 'CONTENT_NOT_AVAILABLE' && (
              <p className="cc-inline-hint">
                Este título ya no está disponible en el catálogo.
              </p>
            )}
            {['SESSION_CLOSED', 'SESSION_CONFLICT'].includes(error.code) && (
              <p className="cc-inline-hint">
                La reproducción cambió en otra pestaña o dispositivo. Inicia una nueva sesión para continuar.
              </p>
            )}
            {!session && error.status !== 401 && (
              <button type="button" className="cc-btn cc-btn-primary" disabled={loading} onClick={startSession}>
                Reintentar reproducción
              </button>
            )}
            {(error.code === 'PROFILE_INACTIVE' || error.code === 'PROFILE_NOT_ALLOWED') && (
              <p className="cc-inline-hint">
                <Link to="/profiles">Seleccionar un perfil activo</Link>.
              </p>
            )}
          </div>
        )}

        {session && !loading && (
          <section className="cc-player-card" aria-label={`Reproductor de ${displayTitle}`}>
            <div className="cc-video-stage">
              <video
                ref={videoRef}
                className={`cc-video-element ${showingIntro ? '' : 'is-hidden'}`}
                src={videoSrc}
                poster={coverSrc}
                muted={muted}
                playsInline
                onLoadedMetadata={(e) => {
                  const dur = Number(e.currentTarget.duration);
                  if (Number.isFinite(dur) && dur > 0) {
                    setIntroDuration(Math.floor(dur));
                  }
                }}
              />
              {!showingIntro && (
                <div className="cc-black-screen" aria-live="off">
                  <span className="cc-black-screen-time">
                    {formatClock(clampedVisual)} / {formatClock(effectiveDuration)}
                  </span>
                </div>
              )}
              {showingIntro && session.open && (
                <button
                  type="button"
                  className="cc-btn cc-btn-ghost cc-btn-compact cc-unmute-pill"
                  onClick={toggleMute}
                  aria-label={muted ? 'Activar sonido' : 'Silenciar'}
                >
                  {muted ? <VolumeX size={15} aria-hidden="true" /> : <Volume2 size={15} aria-hidden="true" />}
                  <span>{muted ? 'Activar sonido' : 'Sonido'}</span>
                </button>
              )}
            </div>

            <div className="cc-player-head">
              <div className="cc-player-title-row">
                <img
                  src={coverSrc}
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
                    {session.open
                      ? autoPlaying
                        ? 'Reproduciendo'
                        : 'En pausa'
                      : session.completed
                        ? 'Completado'
                        : 'Pausado'}
                  </p>
                </div>
              </div>
              {session.completed && (
                <span className="cc-state-pill is-active">
                  <CheckCircle2 size={14} aria-hidden="true" /> Completado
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
                  <strong>{formatClock(displayPosition)}</strong>
                </span>
                <span>
                  <strong>{formatClock(effectiveDuration)}</strong> ({pct}%)
                </span>
              </div>
              <input
                type="range"
                className="cc-timeline-scrubber"
                min={0}
                max={effectiveDuration}
                value={displayPosition}
                disabled={!session.open || busy}
                style={{ '--cc-progress-pct': `${pct}%` }}
                aria-label={`Línea de tiempo de ${displayTitle}: ${formatClock(displayPosition)} de ${formatClock(effectiveDuration)}`}
                onInput={(e) => setScrubValue(Number(e.currentTarget.value))}
                onChange={(e) => setScrubValue(Number(e.currentTarget.value))}
                onPointerUp={(e) => commitSeek(e.currentTarget.value)}
                onKeyUp={(e) => {
                  if (['ArrowLeft', 'ArrowRight', 'Home', 'End', 'PageUp', 'PageDown'].includes(e.key)) {
                    commitSeek(e.currentTarget.value);
                  }
                }}
              />
              <p className="cc-muted-text">
                Tiempo visto: <strong>{formatClock(session.watchedSeconds)}</strong>
              </p>
            </div>

            <div className="cc-player-controls">
              {session.open ? (
                <>
                  {!autoPlaying ? (
                    <button
                      type="button"
                      className="cc-btn cc-btn-primary"
                      disabled={busy}
                      onClick={() => {
                        setAutoPlaying(true);
                        setStatusMessage('');
                      }}
                    >
                      <Play size={16} aria-hidden="true" />
                      <span>Reanudar</span>
                    </button>
                  ) : (
                    <button
                      type="button"
                      className="cc-btn cc-btn-ghost"
                      disabled={busy}
                      onClick={() =>
                        dispatchEvent(
                          { type: 'PAUSE' },
                          'Progreso guardado.',
                          true
                        )
                      }
                    >
                      <Pause size={16} aria-hidden="true" />
                      <span>Pausar</span>
                    </button>
                  )}
                  <button
                    type="button"
                    className="cc-btn cc-btn-ghost"
                    disabled={busy}
                    onClick={() => {
                      const nextPos = Math.min(effectiveDuration, clampedVisual + 300);
                      dispatchEvent(
                        { type: 'SEEK', positionSeconds: nextPos },
                        `Adelantado a ${formatClock(nextPos)}.`
                      );
                    }}
                  >
                    <FastForward size={16} aria-hidden="true" />
                    <span>+5 min</span>
                  </button>
                  <button
                    type="button"
                    className="cc-btn cc-btn-primary"
                    disabled={busy}
                    onClick={() =>
                      dispatchEvent(
                        { type: 'FINISH' },
                        '¡Título completado!',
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
                  <span>{session.completed ? 'Volver a ver' : 'Reanudar'}</span>
                </button>
              )}
            </div>
          </section>
        )}
      </main>
    </>
  );
}
