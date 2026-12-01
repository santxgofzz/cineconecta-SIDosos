package co.edu.icesi.cineconecta.playback;

import co.edu.icesi.cineconecta.common.resilience.TransientRetry;
import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingProgressDocument;
import co.edu.icesi.cineconecta.persistence.mongo.repository.ViewingProgressRepository;
import co.edu.icesi.cineconecta.persistence.mongo.repository.ViewingSessionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DuplicateKeyException;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProgressServiceTest {
    private static final Instant T = Instant.parse("2026-11-20T10:00:00Z");

    @Test
    void recoveryScansBeyondRepeatedSessionsOfOneTitle() {
        var repo = mock(ViewingProgressRepository.class);
        var sessions = mock(ViewingSessionRepository.class);
        var recent = new co.edu.icesi.cineconecta.persistence.mongo.document.ViewingSessionDocument(
                "recent", 15L, 1L, "movie", null, "movie", "movie", T, 20, 1000);
        var missing = new co.edu.icesi.cineconecta.persistence.mongo.document.ViewingSessionDocument(
                "missing", 15L, 1L, "doc", null, "doc", "documentary", T.minusSeconds(1), 30, 1000);
        when(sessions.findByProfileIdOrderByLastEventAtDesc(eq(15L), any()))
                .thenAnswer(i -> ((org.springframework.data.domain.Pageable) i.getArgument(1)).getPageNumber() == 0
                        ? java.util.Collections.nCopies(20, recent) : java.util.List.of(missing));
        new ProgressService(repo, sessions, new TransientRetry(3, 0)).recoverRecentSessions(15L, 20);
        verify(repo).upsert(argThat(p -> p.getLastSessionId().equals("missing")));
    }

    @ParameterizedTest(name = "{0}/{1} -> {2}")
    @CsvSource({
            "0, 1000, false",
            "899, 1000, false",
            "900, 1000, true",
            "1000, 1000, true",
            "5237, 5820, false",  // 89.98 %
            "5238, 5820, true",   // 90.0 %
            "10, 0, false"
    })
    void ninetyPercentBoundary(int position, int duration, boolean expected) {
        assertEquals(expected, ProgressService.reachesCompletion(position, duration));
    }

    @Test
    @DisplayName("CP01: Duración 120 -> 90 min con 85 min vistos marca completado y reanuda en 0")
    void reconcileMarksCompletedAndResumesAtZeroWhenShrinkCrossesNinetyPercent() {
        ViewingProgressRepository repo = mock(ViewingProgressRepository.class);
        ViewingSessionRepository sessions = mock(ViewingSessionRepository.class);
        ProgressService service = new ProgressService(repo, sessions, new TransientRetry(3, 0));

        ViewingProgressDocument pending = ViewingProgressDocument.of(
                15L, "CNT-001", null, "CNT-001", 5100, false, T, "SES-1", 4);
        when(repo.findByProfileIdAndUnitKey(15L, "CNT-001")).thenReturn(Optional.of(pending));
        when(sessions.findTopByProfileIdAndUnitKeyOrderByLastEventAtDescIdDesc(15L, "CNT-001"))
                .thenReturn(Optional.empty());

        ProgressService.ReconciledProgress rec = service.reconcile(pending, 5400);

        assertTrue(rec.completed());
        assertTrue(rec.persisted());
        assertEquals(5100, rec.positionSeconds());
        assertEquals(94, rec.percent());
        verify(repo).reconcile(argThat(saved ->
                saved.isCompleted() && saved.getLastPositionSeconds() == 5100 && saved.getLastEventSeq() == 4));

        // Al reanudar tras el cambio a 90 min ya está completado -> parte desde 0.
        pending = ViewingProgressDocument.of(15L, "CNT-001", null, "CNT-001", 5100, true, T, "SES-1", 4);
        when(repo.findByProfileIdAndUnitKey(15L, "CNT-001")).thenReturn(Optional.of(pending));
        assertEquals(0, service.resumePosition(15L, "CNT-001", 5400));
    }

    @Test
    @DisplayName("CP02: Duración 120 -> 60 min con 85 min vistos ajusta posición al tope y persiste")
    void reconcileClampsPositionAndMarksCompletedWhenPositionExceedsNewDuration() {
        ViewingProgressRepository repo = mock(ViewingProgressRepository.class);
        ProgressService service = new ProgressService(repo, new TransientRetry(3, 0));

        ViewingProgressDocument pending = ViewingProgressDocument.of(
                15L, "DOC-001", null, "DOC-001", 5100, false, T, "SES-2", 2);

        ProgressService.ReconciledProgress rec = service.reconcile(pending, 3600);

        assertTrue(rec.completed());
        assertTrue(rec.persisted());
        assertEquals(3600, rec.positionSeconds());
        assertEquals(100, rec.percent());
        verify(repo).reconcile(argThat(saved ->
                saved.getLastPositionSeconds() == 3600 && saved.isCompleted() && saved.getLastEventSeq() == 2));
    }

    @Test
    @DisplayName("CP03: Aumento de duración recalcula porcentaje sin perder progreso ni marcar completado")
    void reconcileRecalculatesPercentWhenDurationIncreases() {
        ViewingProgressRepository repo = mock(ViewingProgressRepository.class);
        ProgressService service = new ProgressService(repo, new TransientRetry(3, 0));

        ViewingProgressDocument pending = ViewingProgressDocument.of(
                15L, "CNT-002", "EP-002-01", "EP-002-01", 500, false, T, "SES-3", 1);

        ProgressService.ReconciledProgress rec = service.reconcile(pending, 2000);

        assertFalse(rec.completed());
        assertFalse(rec.persisted());
        assertEquals(500, rec.positionSeconds());
        assertEquals(25, rec.percent());
        verify(repo, never()).upsert(any());
    }

    @Test
    @DisplayName("Si ya estaba completado y aumenta la duración, permanece completado")
    void completedContentRemainsCompletedWhenDurationIncreases() {
        ViewingProgressRepository repo = mock(ViewingProgressRepository.class);
        ProgressService service = new ProgressService(repo, new TransientRetry(3, 0));

        ViewingProgressDocument completed = ViewingProgressDocument.of(
                15L, "CNT-001", null, "CNT-001", 900, true, T, "SES-4", 5);

        ProgressService.ReconciledProgress rec = service.reconcile(completed, 2000);

        assertTrue(rec.completed());
        verify(repo, never()).upsert(any());
    }

    @Test
    @DisplayName("Si un evento concurrente ganó antes de persistir la reconciliación, no falla")
    void reconcileIgnoresConcurrentDuplicateKey() {
        ViewingProgressRepository repo = mock(ViewingProgressRepository.class);
        doThrow(new DuplicateKeyException("newer exists")).when(repo).reconcile(any());
        ProgressService service = new ProgressService(repo, new TransientRetry(3, 0));

        ViewingProgressDocument pending = ViewingProgressDocument.of(
                15L, "CNT-001", null, "CNT-001", 5100, false, T, "SES-5", 1);

        ProgressService.ReconciledProgress rec = service.reconcile(pending, 5400);

        assertTrue(rec.completed());
        assertFalse(rec.persisted());
    }
}
