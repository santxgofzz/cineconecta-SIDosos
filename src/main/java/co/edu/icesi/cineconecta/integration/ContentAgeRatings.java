package co.edu.icesi.cineconecta.integration;

import java.util.List;

public final class ContentAgeRatings {
    // Valores del catálogo DM_AGE_RATINGS inicializado por database/oracle/03_seed.sql.
    public static final List<Integer> VALUES = List.of(0, 7, 12, 15, 18);

    private ContentAgeRatings() {}

    public static boolean isValid(Integer rating) {
        return rating != null && VALUES.contains(rating);
    }
}
