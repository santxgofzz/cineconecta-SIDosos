package co.edu.icesi.cineconecta.playback;

import co.edu.icesi.cineconecta.common.resilience.TransientRetry;
import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingProgressDocument;
import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingSessionDocument;
import co.edu.icesi.cineconecta.persistence.mongo.repository.ViewingProgressRepository;
import co.edu.icesi.cineconecta.persistence.mongo.repository.ViewingSessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Progreso actual por (perfil, unidad) — RF-19, RF-20.
 * <ul>
 *   <li>Se deriva de la sesión: guarda la última posición, la actividad más
 *       reciente, la secuencia del evento y la sesión que lo produjo (la duración oficial permanece en {@code contents}).</li>
 *   <li>Reconcilia posición y estado {@code completed} cuando el administrador cambia la duración oficial.</li>
 *   <li>Recupera de forma idempotente escrituras parciales desde {@code viewing_sessions} sin depender del reintento del cliente.</li>
 *   <li>Completado al finalizar manualmente o con posición &gt;= 90 % de la duración.</li>
 *   <li>Una sesión nueva sobre una unidad completada empieza en 0 y restablece el
 *       progreso; las sesiones históricas no se tocan.</li>
 *   <li>Un evento antiguo (reintento tardío) no sobrescribe un progreso más reciente.</li>
 * </ul>
 */
@Service
public class ProgressService {
    private final ViewingProgressRepository repository;
    private final ViewingSessionRepository sessions;
    private final TransientRetry retry;

    public record ReconciledProgress(ViewingProgressDocument progress, int positionSeconds, int durationSeconds,
                                     int percent, boolean completed, boolean persisted) {}

    @Autowired
    public ProgressService(ViewingProgressRepository repository, ViewingSessionRepository sessions, TransientRetry retry) {
        this.repository = repository;
        this.sessions = sessions;
        this.retry = retry;
    }

    public ProgressService(ViewingProgressRepository repository, TransientRetry retry) {
        this(repository, null, retry);
    }

    /** Regla del 90 %, en aritmética entera para evitar redondeos. */
    public static boolean reachesCompletion(int positionSeconds, int durationSeconds) {
        return durationSeconds > 0 && (long) positionSeconds * 10 >= (long) durationSeconds * 9;
    }

    /**
     * Reconcilia un documento de progreso frente a la duración vigente en el catálogo.
     * Ajusta la posición si excede la nueva duración, marca como completado si alcanza >= 90 %
     * y persiste en {@code viewing_progress} cuando el estado cambia (sin tocar sesiones históricas).
     */
    public ReconciledProgress reconcile(ViewingProgressDocument p, int currentDurationSeconds) {
        if (currentDurationSeconds <= 0) {
            return new ReconciledProgress(p, p.getLastPositionSeconds(), 0, 0, p.isCompleted(), false);
        }
        int adjustedPos = Math.max(0, Math.min(p.getLastPositionSeconds(), currentDurationSeconds));
        boolean completed = p.isCompleted() || reachesCompletion(adjustedPos, currentDurationSeconds);
        int pct = (int) Math.min(100, 100L * adjustedPos / currentDurationSeconds);

        if (adjustedPos == p.getLastPositionSeconds() && completed == p.isCompleted()) {
            return new ReconciledProgress(p, adjustedPos, currentDurationSeconds, pct, completed, false);
        }

        ViewingProgressDocument reconciled = ViewingProgressDocument.of(
                p.getProfileId(), p.getContentId(), p.getEpisodeId(), p.getUnitKey(),
                adjustedPos, completed, p.getLastActivityAt(), p.getLastSessionId(), p.getLastEventSeq());
        boolean persisted = false;
        try {
            retry.run(() -> repository.reconcile(reconciled));
            persisted = true;
        } catch (DuplicateKeyException newerExists) {
            // Ya existe un evento o sesión más reciente: conservamos el estado más reciente.
        }
        return new ReconciledProgress(reconciled, adjustedPos, currentDurationSeconds, pct, completed, persisted);
    }

    /** Reconstruye el progreso derivado de la última sesión persistida para una unidad si hubo escritura parcial. */
    public void recoverFromLatestSession(long profileId, String unitKey) {
        if (sessions == null) {
            return;
        }
        retry.call(() -> sessions.findTopByProfileIdAndUnitKeyOrderByLastEventAtDescIdDesc(profileId, unitKey))
                .ifPresent(this::record);
    }

    /** Reconcilia en {@code viewing_progress} las sesiones recientes del perfil que pudieron quedar rezagadas. */
    public void recoverRecentSessions(long profileId, int scanLimit) {
        if (sessions == null) {
            return;
        }
        int limit = Math.max(1, scanLimit);
        Map<String, ViewingSessionDocument> latestByUnit = new LinkedHashMap<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int page = 0; ; page++) {
            final int currentPage = page;
            List<ViewingSessionDocument> recent = retry.call(() ->
                    sessions.findByProfileIdOrderByLastEventAtDesc(profileId, PageRequest.of(currentPage, limit)));
            if (recent == null || recent.isEmpty()) break;
            boolean advanced = false;
            for (ViewingSessionDocument s : recent) {
                advanced |= seen.add(s.getId());
                if (s.getUnitKey() != null) {
                    latestByUnit.putIfAbsent(s.getUnitKey(), s);
                }
            }
            if (recent.size() < limit || !advanced) break;
        }
        latestByUnit.values().forEach(this::record);
    }

    /**
     * Posición desde la que se reanuda: primero recupera cualquier escritura parcial desde
     * {@code viewing_sessions} y reconcilia contra {@code durationSeconds}; 0 si completada o inexistente.
     */
    public int resumePosition(long profileId, String unitKey, int durationSeconds) {
        recoverFromLatestSession(profileId, unitKey);
        return retry.call(() -> repository.findByProfileIdAndUnitKey(profileId, unitKey))
                .map(p -> reconcile(p, durationSeconds))
                .filter(r -> !r.completed())
                .map(ReconciledProgress::positionSeconds)
                .orElse(0);
    }

    public void record(ViewingSessionDocument s) {
        ViewingProgressDocument progress = fromSession(s);
        try {
            retry.run(() -> repository.upsert(progress));
        } catch (DuplicateKeyException newerExists) {
            // El filtro no coincidió porque ya hay progreso más reciente de otra sesión o secuencia: se conserva ese.
        }
    }

    /** Derives a coherent current view without rewriting historical session snapshots. */
    public ReconciledProgress reconcileSession(ViewingSessionDocument s, int durationSeconds) {
        var current = retry.call(() -> repository.findByProfileIdAndUnitKey(s.getProfileId(), s.getUnitKey()))
                .filter(p -> java.util.Objects.equals(p.getLastSessionId(), s.getId())
                        && p.getLastEventSeq() == s.getLastEventSeq())
                .orElseGet(() -> fromSession(s));
        return reconcile(current, durationSeconds);
    }

    private static ViewingProgressDocument fromSession(ViewingSessionDocument s) {
        return ViewingProgressDocument.of(s.getProfileId(), s.getContentId(), s.getEpisodeId(),
                s.getUnitKey(), s.getLastPositionSeconds(), s.isCompletedSnapshot(),
                s.getLastEventAt(), s.getId(), s.getLastEventSeq());
    }
}
