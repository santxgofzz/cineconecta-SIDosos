package co.edu.icesi.cineconecta.watchlist;

import co.edu.icesi.cineconecta.integration.CatalogEntry;
import co.edu.icesi.cineconecta.persistence.mongo.document.MyListItemDocument;

import java.time.Instant;
import java.util.List;

/**
 * Elemento de Mi lista para la interfaz. {@code available=false} distingue
 * títulos retirados, fuera de clasificación o ya inexistentes que permanecen en la lista.
 */
public record MyListEntryView(String contentId, String title, String type, Integer releaseYear,
                              Integer ageRating, String coverUrl, List<String> genres,
                              Instant addedAt, boolean available, String availability) {
    public static final String AVAILABLE = "AVAILABLE";
    public static final String RETIRED = "RETIRED";
    public static final String UNAVAILABLE = "UNAVAILABLE";

    static MyListEntryView of(MyListItemDocument item, CatalogEntry content) {
        return of(item, content, Integer.MAX_VALUE);
    }

    static MyListEntryView of(MyListItemDocument item, CatalogEntry content, int maxAgeRating) {
        if (content == null) {
            return new MyListEntryView(item.getContentId(), null, null, null, null, null, List.of(),
                    item.getAddedAt(), false, UNAVAILABLE);
        }
        boolean allowedByAge = content.ageRatingOrMax() <= maxAgeRating;
        boolean playable = content.isPublished() && allowedByAge;
        String availability = playable ? AVAILABLE : content.isRetired() ? RETIRED : UNAVAILABLE;
        return new MyListEntryView(item.getContentId(), content.title(), content.type(), content.releaseYear(),
                content.ageRating(), content.coverUrl(), content.genres(), item.getAddedAt(),
                playable, availability);
    }
}
