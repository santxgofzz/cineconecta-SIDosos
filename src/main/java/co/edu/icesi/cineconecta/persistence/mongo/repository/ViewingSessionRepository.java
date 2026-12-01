package co.edu.icesi.cineconecta.persistence.mongo.repository;

import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingSessionDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

/**
 * Las sesiones solo se insertan o se actualizan de forma condicional
 * ({@link ViewingSessionStore}); nunca se borran.
 */
public interface ViewingSessionRepository extends MongoRepository<ViewingSessionDocument, String>, ViewingSessionStore {
    /** Historial: usa el índice ix_sessions_profile_history. */
    Page<ViewingSessionDocument> findByProfileIdOrderByStartedAtDesc(Long profileId, Pageable pageable);

    /** Sesiones abiertas (sin endedAt) de una unidad, para cerrarlas como interrumpidas. */
    List<ViewingSessionDocument> findByProfileIdAndUnitKeyAndEndedAtIsNull(Long profileId, String unitKey);

    /** Sesión más reciente por actividad de una unidad, fuente de recuperación ante fallos parciales. */
    Optional<ViewingSessionDocument> findTopByProfileIdAndUnitKeyOrderByLastEventAtDescIdDesc(Long profileId, String unitKey);

    /** Últimas sesiones por actividad del perfil, para recuperar progreso faltante al consultar Continuar viendo. */
    @org.springframework.data.mongodb.repository.Query(value = "{'profileId': ?0}", sort = "{'lastEventAt': -1, '_id': -1}")
    List<ViewingSessionDocument> findByProfileIdOrderByLastEventAtDesc(Long profileId, Pageable pageable);
}
