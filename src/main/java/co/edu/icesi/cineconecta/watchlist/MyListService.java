package co.edu.icesi.cineconecta.watchlist;

import co.edu.icesi.cineconecta.common.error.ApiException;
import co.edu.icesi.cineconecta.common.error.ErrorCodes;
import co.edu.icesi.cineconecta.common.resilience.TransientRetry;
import co.edu.icesi.cineconecta.integration.CatalogEntry;
import co.edu.icesi.cineconecta.integration.CatalogGateway;
import co.edu.icesi.cineconecta.integration.ProfileAccess;
import co.edu.icesi.cineconecta.integration.ProfileGuard;
import co.edu.icesi.cineconecta.persistence.mongo.document.MyListItemDocument;
import co.edu.icesi.cineconecta.persistence.mongo.repository.MyListRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Mi lista (RF-15). Reglas:
 * <ul>
 *   <li>El perfil debe pertenecer a la cuenta autenticada y estar activo (Oracle).</li>
 *   <li>Solo se agregan contenidos publicados y permitidos para la edad del perfil.</li>
 *   <li>Agregar dos veces es idempotente: el índice único (profileId, contentId)
 *       resuelve incluso solicitudes simultáneas o reintentos entre dispositivos.</li>
 *   <li>Retirar es idempotente y funciona aunque el contenido ya esté retirado.</li>
 *   <li>Al listar, los títulos retirados o inexistentes permanecen y se marcan como no disponibles.</li>
 * </ul>
 */
@Service
public class MyListService {
    private static final int MAX_CONTENT_ID_LENGTH = 128;
    private static final Comparator<MyListItemDocument> LIST_ORDER = Comparator
            .comparing(MyListItemDocument::getAddedAt, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(MyListItemDocument::getContentId, Comparator.nullsLast(Comparator.naturalOrder()));

    private final MyListRepository repository;
    private final CatalogGateway catalog;
    private final ProfileGuard profiles;
    private final TransientRetry retry;
    private final Clock clock;

    public MyListService(MyListRepository repository, CatalogGateway catalog, ProfileGuard profiles,
                         TransientRetry retry, Clock clock) {
        this.repository = repository;
        this.catalog = catalog;
        this.profiles = profiles;
        this.retry = retry;
        this.clock = clock;
    }

    public record AddResult(MyListEntryView entry, boolean created) {}

    public record ItemStatus(String contentId, boolean inList, MyListEntryView item) {}

    public AddResult add(long accountId, long profileId, String rawContentId) {
        ProfileAccess profile = profiles.requireOwnedActiveProfile(accountId, profileId);
        String contentId = normalizeContentId(rawContentId);

        CatalogEntry content = mongo(() -> retry.call(() -> catalog.findById(contentId)))
                .orElseThrow(() -> ApiException.notFound(ErrorCodes.CONTENT_NOT_FOUND, "El contenido no existe."));
        if (!content.isPublished()) {
            throw ApiException.conflict(ErrorCodes.CONTENT_NOT_AVAILABLE,
                    "El contenido no está disponible y no puede agregarse a Mi lista.");
        }
        if (content.ageRatingOrMax() > profile.maxAgeRating()) {
            throw ApiException.forbidden(ErrorCodes.AGE_RATING_EXCEEDED,
                    "El contenido supera la clasificación permitida para el perfil.");
        }

        Optional<MyListItemDocument> existing = mongo(() -> retry.call(
                () -> repository.findByProfileIdAndContentId(profileId, contentId)));
        if (existing.isPresent()) {
            return new AddResult(MyListEntryView.of(existing.get(), content, profile.maxAgeRating()), false);
        }

        Instant now = clock.instant();
        try {
            MyListItemDocument saved = mongo(() -> retry.call(
                    () -> repository.insert(new MyListItemDocument(profileId, contentId, now))));
            return new AddResult(MyListEntryView.of(saved, content, profile.maxAgeRating()), true);
        } catch (DuplicateKeyException dup) {
            // Otra sesión o dispositivo ya insertó la misma pareja (profileId, contentId).
            Optional<MyListItemDocument> stored = mongo(() -> retry.call(
                    () -> repository.findByProfileIdAndContentId(profileId, contentId)));
            if (stored.isPresent()) {
                return new AddResult(MyListEntryView.of(stored.get(), content, profile.maxAgeRating()), false);
            }
            throw ApiException.conflict(ErrorCodes.CONTENT_CONFLICT,
                    "La lista cambió durante la solicitud. Vuelve a intentar.");
        }
    }

    /** @return true si se eliminó, false si no estaba (idempotente). */
    public boolean remove(long accountId, long profileId, String rawContentId) {
        profiles.requireOwnedActiveProfile(accountId, profileId);
        String contentId = normalizeContentId(rawContentId);
        long deleted = mongo(() -> retry.call(() -> repository.deleteByProfileIdAndContentId(profileId, contentId)));
        return deleted > 0;
    }

    public ItemStatus status(long accountId, long profileId, String rawContentId) {
        ProfileAccess profile = profiles.requireOwnedActiveProfile(accountId, profileId);
        String contentId = normalizeContentId(rawContentId);
        Optional<MyListItemDocument> stored = mongo(() -> retry.call(
                () -> repository.findByProfileIdAndContentId(profileId, contentId)));
        if (stored.isEmpty()) {
            return new ItemStatus(contentId, false, null);
        }
        CatalogEntry content = mongo(() -> retry.call(() -> catalog.findById(contentId))).orElse(null);
        return new ItemStatus(contentId, true, MyListEntryView.of(stored.get(), content, profile.maxAgeRating()));
    }

    public List<MyListEntryView> list(long accountId, long profileId) {
        ProfileAccess profile = profiles.requireOwnedActiveProfile(accountId, profileId);
        List<MyListItemDocument> items = mongo(() -> retry.call(
                () -> repository.findByProfileIdOrderByAddedAtDesc(profileId)));
        if (items.isEmpty()) {
            return List.of();
        }
        List<String> ids = items.stream().map(MyListItemDocument::getContentId).distinct().toList();
        Map<String, CatalogEntry> contents = mongo(() -> retry.call(() -> catalog.findByIds(ids)));
        return items.stream()
                .sorted(LIST_ORDER)
                .map(i -> MyListEntryView.of(i, contents.get(i.getContentId()), profile.maxAgeRating()))
                .toList();
    }

    static String normalizeContentId(String rawContentId) {
        if (rawContentId == null) {
            throw ApiException.badRequest(ErrorCodes.INVALID_CONTENT, "Debes indicar el identificador del contenido.");
        }
        String trimmed = rawContentId.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_CONTENT_ID_LENGTH) {
            throw ApiException.badRequest(ErrorCodes.INVALID_CONTENT, "El identificador del contenido no es válido.");
        }
        return trimmed;
    }

    private static <T> T mongo(java.util.function.Supplier<T> op) {
        try {
            return op.get();
        } catch (DuplicateKeyException dup) {
            throw dup;
        } catch (DataAccessException ex) {
            throw ApiException.unavailable(ErrorCodes.MONGO_UNAVAILABLE,
                    "No se pudo confirmar la operación en Mi lista: la base de catálogo no está disponible.", ex);
        }
    }
}
