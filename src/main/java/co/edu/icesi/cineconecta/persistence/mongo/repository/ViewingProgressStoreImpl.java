package co.edu.icesi.cineconecta.persistence.mongo.repository;

import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingProgressDocument;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

class ViewingProgressStoreImpl implements ViewingProgressStore {
    private final MongoTemplate mongo;

    ViewingProgressStoreImpl(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    /**
     * Solo actualiza si:
     * <ul>
     *   <li>proviene de la misma sesión con {@code lastEventSeq >} al persistido
     *       (bloquea eventos antiguos de la misma sesión, mantiene idempotencia y
     *       permite retrocesos legítimos con {@code seq} mayor). Solo una reconciliación
     *       de duración puede actualizar la misma secuencia; o</li>
     *   <li>proviene de otra sesión más reciente en {@code lastActivityAt}, con
     *       desempate determinista por {@code lastSessionId} en timestamps iguales.</li>
     * </ul>
     * Si existe un progreso más nuevo, el filtro no coincide, el upsert intenta
     * insertar y el índice único {@code uq_progress_profile_unit} lanza
     * {@code DuplicateKeyException}, que {@code ProgressService} interpreta como
     * "ya hay algo más nuevo".
     */
    @Override
    public void upsert(ViewingProgressDocument p) {
        write(p, false);
    }

    @Override
    public void reconcile(ViewingProgressDocument p) {
        write(p, true);
    }

    private void write(ViewingProgressDocument p, boolean reconciliation) {
        Criteria sameSessionNotOlder = new Criteria().andOperator(
                Criteria.where("lastSessionId").is(p.getLastSessionId()),
                new Criteria().orOperator(
                        Criteria.where("lastEventSeq").exists(false),
                        Criteria.where("lastEventSeq").is(null),
                        reconciliation ? Criteria.where("lastEventSeq").lte(p.getLastEventSeq())
                                : Criteria.where("lastEventSeq").lt(p.getLastEventSeq())));

        Criteria differentSessionOlderOrTieBreak = new Criteria().andOperator(
                Criteria.where("lastSessionId").ne(p.getLastSessionId()),
                new Criteria().orOperator(
                        Criteria.where("lastActivityAt").lt(p.getLastActivityAt()),
                        new Criteria().andOperator(
                                Criteria.where("lastActivityAt").is(p.getLastActivityAt()),
                                new Criteria().orOperator(
                                        Criteria.where("lastSessionId").is(null),
                                        Criteria.where("lastSessionId").lt(p.getLastSessionId())))));

        Criteria notNewer = new Criteria().orOperator(sameSessionNotOlder, differentSessionOlderOrTieBreak);
        Query query = Query.query(new Criteria().andOperator(
                Criteria.where("profileId").is(p.getProfileId()),
                Criteria.where("unitKey").is(p.getUnitKey()),
                notNewer));
        Update update = new Update()
                .set("profileId", p.getProfileId())
                .set("unitKey", p.getUnitKey())
                .set("contentId", p.getContentId())
                .set("lastPositionSeconds", p.getLastPositionSeconds())
                .set("completed", p.isCompleted())
                .set("lastActivityAt", p.getLastActivityAt())
                .set("lastSessionId", p.getLastSessionId())
                .set("lastEventSeq", p.getLastEventSeq());
        if (p.getEpisodeId() != null) {
            update.set("episodeId", p.getEpisodeId());
        }
        mongo.upsert(query, update, ViewingProgressDocument.class);
    }
}
