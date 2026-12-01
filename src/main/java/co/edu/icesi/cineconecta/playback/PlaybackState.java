package co.edu.icesi.cineconecta.playback;

import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingSessionDocument;

import java.time.Instant;

/** Estado de una sesión devuelto al reproductor simulado. */
public record PlaybackState(String sessionId, String contentId, String episodeId, String unitKey,
                            String contentType, int positionSeconds, int watchedSeconds, int durationSeconds,
                            boolean completed, boolean open, String endReason, int lastEventSeq,
                            Instant startedAt, Instant endedAt) {
    static PlaybackState of(ViewingSessionDocument s) {
        return of(s, s.getDurationSecondsSnapshot());
    }

    static PlaybackState of(ViewingSessionDocument s, int currentDurationSeconds) {
        return of(s, currentDurationSeconds, s.getLastPositionSeconds(), s.isCompletedSnapshot());
    }

    static PlaybackState of(ViewingSessionDocument s, int currentDurationSeconds, int positionSeconds, boolean completed) {
        return new PlaybackState(s.getId(), s.getContentId(), s.getEpisodeId(), s.getUnitKey(),
                s.getContentTypeSnapshot(), positionSeconds, s.getWatchedSeconds(),
                currentDurationSeconds, completed, s.isOpen(), s.getEndReason(),
                s.getLastEventSeq(), s.getStartedAt(), s.getEndedAt());
    }
}
