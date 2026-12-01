package co.edu.icesi.cineconecta.playback;

import co.edu.icesi.cineconecta.common.error.ApiException;
import co.edu.icesi.cineconecta.common.error.ErrorCodes;
import co.edu.icesi.cineconecta.common.resilience.TransientRetry;
import co.edu.icesi.cineconecta.integration.CatalogEntry;
import co.edu.icesi.cineconecta.integration.CatalogGateway;
import co.edu.icesi.cineconecta.integration.ProfileAccess;
import co.edu.icesi.cineconecta.integration.ProfileGuard;
import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingProgressDocument;
import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingSessionDocument;
import co.edu.icesi.cineconecta.persistence.mongo.repository.ViewingProgressRepository;
import co.edu.icesi.cineconecta.persistence.mongo.repository.ViewingSessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/** Continuar viendo (RF-21) e historial de sesiones (RF-18, RNF-07). */
@Service
public class ActivityService {
    static final int MAX_PAGE = 50;
    private static final int MAX_SCAN_PAGES = 10;

    private final ProfileGuard profiles;
    private final ViewingProgressRepository progress;
    private final ViewingSessionRepository sessions;
    private final ProgressService progressService;
    private final CatalogGateway catalog;
    private final TransientRetry retry;

    @Autowired
    public ActivityService(ProfileGuard profiles, ViewingProgressRepository progress,
                           ViewingSessionRepository sessions, ProgressService progressService,
                           CatalogGateway catalog, TransientRetry retry) {
        this.profiles = profiles;
        this.progress = progress;
        this.sessions = sessions;
        this.progressService = progressService;
        this.catalog = catalog;
        this.retry = retry;
    }

    public ActivityService(ProfileGuard profiles, ViewingProgressRepository progress,
                           ViewingSessionRepository sessions, CatalogGateway catalog, TransientRetry retry) {
        this(profiles, progress, sessions, new ProgressService(progress, sessions, retry), catalog, retry);
    }

    public record ContinueItem(String contentId, String episodeId, String unitKey, String title, String unitTitle,
                               String contentType, int positionSeconds, int durationSeconds, int percent,
                               Instant lastActivityAt) {}

    public record HistoryItem(String sessionId, String contentId, String episodeId, String title,
                              String contentType, Instant startedAt, Instant endedAt, int watchedSeconds,
                              int lastPositionSeconds, String endReason, boolean contentAvailable) {}

    public record HistoryPage(List<HistoryItem> items, int page, int size, long totalItems, int totalPages) {}

    /**
     * Pendientes ordenados por actividad más reciente. Recupera escrituras parciales
     * recientes desde {@code viewing_sessions}, reconcilia la duración vigente
     * excluyendo los que alcanzaron >= 90 % y explora lotes adicionales cuando hay
     * contenidos retirados o fuera de la clasificación del perfil.
     */
    public List<ContinueItem> continueWatching(long accountId, long profileId, int limit) {
        ProfileAccess profile = profiles.requireOwnedActiveProfile(accountId, profileId);
        int size = Math.max(1, Math.min(limit, MAX_PAGE));
        int batchSize = size * 3;

        mongo(() -> {
            progressService.recoverRecentSessions(profileId, Math.max(batchSize, 20));
            return null;
        });

        List<ContinueItem> items = new ArrayList<>(size);
        // Read the bounded candidate set before reconciliation removes completed rows
        // from the pending query; otherwise offset pagination skips valid entries.
        List<ViewingProgressDocument> candidates = new ArrayList<>();
        for (int page = 0; page < MAX_SCAN_PAGES; page++) {
            final int currentPage = page;
            List<ViewingProgressDocument> batch = mongo(() -> retry.call(() ->
                    progress.findByProfileIdAndCompletedFalseOrderByLastActivityAtDesc(
                            profileId, PageRequest.of(currentPage, batchSize))));
            if (batch == null || batch.isEmpty()) {
                break;
            }
            candidates.addAll(batch);
            if (batch.size() < batchSize) break;
        }
        for (int offset = 0; offset < candidates.size() && items.size() < size; offset += batchSize) {
            List<ViewingProgressDocument> batch = candidates.subList(offset, Math.min(offset + batchSize, candidates.size()));
            Map<String, CatalogEntry> contents = mongo(() -> retry.call(() ->
                    catalog.findByIds(batch.stream().map(ViewingProgressDocument::getContentId).distinct().toList())));

            for (ViewingProgressDocument p : batch) {
                CatalogEntry c = contents.get(p.getContentId());
                if (c == null || !c.isPublished() || c.ageRatingOrMax() > profile.maxAgeRating()) {
                    continue;
                }
                Optional<CatalogEntry.Episode> episode = p.getEpisodeId() == null
                        ? Optional.empty()
                        : c.findEpisode(p.getEpisodeId());
                if (p.getEpisodeId() != null && episode.isEmpty()) {
                    continue;
                }

                int durationSeconds = p.getEpisodeId() == null
                        ? nonNegative(c.durationSeconds())
                        : nonNegative(episode.get().durationSeconds());
                ProgressService.ReconciledProgress reconciled =
                        mongo(() -> progressService.reconcile(p, durationSeconds));
                if (reconciled.completed()) {
                    continue;
                }

                String unitTitle = p.getEpisodeId() == null ? c.title() : episode.get().title();
                items.add(new ContinueItem(p.getContentId(), p.getEpisodeId(), p.getUnitKey(), c.title(), unitTitle,
                        c.type(), reconciled.positionSeconds(), reconciled.durationSeconds(),
                        reconciled.percent(), p.getLastActivityAt()));
                if (items.size() >= size) {
                    break;
                }
            }
        }
        return items;
    }

    private static int nonNegative(Integer duration) {
        return duration == null ? 0 : Math.max(0, duration);
    }

    /** Historial completo, incluso de contenidos retirados (marcados como no disponibles). */
    public HistoryPage history(long accountId, long profileId, int page, int size) {
        profiles.requireOwnedActiveProfile(accountId, profileId);
        PageRequest req = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, MAX_PAGE)));
        Page<ViewingSessionDocument> result = mongo(() -> retry.call(() ->
                sessions.findByProfileIdOrderByStartedAtDesc(profileId, req)));
        Map<String, CatalogEntry> contents = mongo(() -> retry.call(() ->
                catalog.findByIds(result.getContent().stream().map(ViewingSessionDocument::getContentId)
                        .distinct().toList())));
        List<HistoryItem> items = result.getContent().stream().map(s -> {
            CatalogEntry c = contents.get(s.getContentId());
            return new HistoryItem(s.getId(), s.getContentId(), s.getEpisodeId(), c == null ? null : c.title(),
                    s.getContentTypeSnapshot(), s.getStartedAt(), s.getEndedAt(), s.getWatchedSeconds(),
                    s.getLastPositionSeconds(), s.getEndReason(), c != null && c.isPublished());
        }).toList();
        return new HistoryPage(items, req.getPageNumber(), req.getPageSize(), result.getTotalElements(),
                result.getTotalPages());
    }

    private static <T> T mongo(Supplier<T> op) {
        try {
            return op.get();
        } catch (DataAccessException ex) {
            throw ApiException.unavailable(ErrorCodes.MONGO_UNAVAILABLE,
                    "No se pudo consultar la actividad: la base de actividad no está disponible.", ex);
        }
    }
}
