package co.edu.icesi.cineconecta.integration;

import org.springframework.data.annotation.PersistenceCreator;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;
import org.springframework.data.mongodb.core.mapping.MongoId;

import java.util.List;
import java.util.Optional;

/**
 * Vista de solo lectura de un documento de {@code contents} con lo necesario
 * para Mi lista y reproducción. El módulo de catálogo es el dueño del documento.
 */
public record CatalogEntry(@MongoId(FieldType.STRING) String id, String type, String title, String status,
                           Integer ageRating, Integer releaseYear, String coverUrl, List<String> genres,
                           Integer durationSeconds, List<Season> seasons) {
    public static final String MOVIE = "movie";
    public static final String SERIES = "series";
    public static final String DOCUMENTARY = "documentary";
    public static final String PUBLISHED = "published";
    public static final String RETIRED = "retired";

    @PersistenceCreator
    public CatalogEntry {
        genres = genres == null ? List.of() : List.copyOf(genres);
    }

    public CatalogEntry(String id, String type, String title, String status, Integer ageRating,
                        Integer durationSeconds, List<Season> seasons) {
        this(id, type, title, status, ageRating, null, null, List.of(), durationSeconds, seasons);
    }

    public record Season(Integer number, List<Episode> episodes) {}

    public record Episode(@Field("id") String id, Integer number, String title, Integer durationSeconds) {}

    public boolean isPublished() { return PUBLISHED.equals(status); }

    public boolean isRetired() { return RETIRED.equals(status); }

    public boolean isSeries() { return SERIES.equals(type); }

    public int ageRatingOrMax() { return ContentAgeRatings.isValid(ageRating) ? ageRating : Integer.MAX_VALUE; }

    public Optional<Episode> findEpisode(String episodeId) {
        if (seasons == null || episodeId == null) return Optional.empty();
        return seasons.stream()
                .filter(s -> s.episodes() != null)
                .flatMap(s -> s.episodes().stream())
                .filter(e -> episodeId.equals(e.id()))
                .findFirst();
    }
}
