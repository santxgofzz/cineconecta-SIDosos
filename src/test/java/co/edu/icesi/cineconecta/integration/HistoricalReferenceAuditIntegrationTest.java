package co.edu.icesi.cineconecta.integration;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * T05 — Auditoría de SOLO LECTURA de referencias históricas Oracle ↔ MongoDB.
 * Recorre {@code viewing_sessions} y verifica contra Oracle que cada sesión:
 * <ul>
 *   <li>referencie una suscripción existente;</li>
 *   <li>pertenezca a un perfil existente de la misma cuenta que la suscripción;</li>
 *   <li>haya iniciado dentro de la vigencia [startsAt, endsAt) de esa suscripción (UTC).</li>
 * </ul>
 * No corrige ni borra nada: clasifica incidencias y propone suscripciones candidatas
 * de la misma cuenta para establecer la procedencia. Escribe el resultado en
 * {@code target/audit/referencias-historicas.md}.
 */
@SpringBootTest(properties = {
        "cineconecta.mongo.ensure-indexes=false",
        "server.port=0"
})
@EnabledIfEnvironmentVariable(named = "RUN_HISTORICAL_REFERENCE_AUDIT", matches = "(?i)true")
class HistoricalReferenceAuditIntegrationTest {
    private static final Logger log = LoggerFactory.getLogger(HistoricalReferenceAuditIntegrationTest.class);
    private static final Duration LOCAL_OFFSET = Duration.ofHours(5); // America/Bogota (UTC-5)

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MongoTemplate mongo;

    record Subscription(long id, long accountId, long planId, Instant startsAt, Instant endsAt) {
        boolean covers(Instant at) {
            return !at.isBefore(startsAt) && at.isBefore(endsAt);
        }
    }

    record Incidence(String sessionId, Long profileId, Long subscriptionId, Instant startedAt,
                     String type, String detail, List<Long> candidates) {}

    @Test
    void auditsHistoricalSessionReferencesWithoutModifyingData() throws IOException {
        Map<Long, Subscription> subscriptions = new HashMap<>();
        jdbc.query("SELECT subscriptionId, ACCOUNTS_accountId, PLANS_planId, startsAt, endsAt FROM SUBSCRIPTIONS",
                rs -> {
                    subscriptions.put(rs.getLong(1), new Subscription(rs.getLong(1), rs.getLong(2), rs.getLong(3),
                            utc(rs.getTimestamp(4)), utc(rs.getTimestamp(5))));
                });
        Map<Long, Long> profileAccount = new HashMap<>();
        jdbc.query("SELECT profileId, ACCOUNTS_accountId FROM PROFILES",
                rs -> {
                    profileAccount.put(rs.getLong(1), rs.getLong(2));
                });

        List<Document> sessions = mongo.getCollection("viewing_sessions")
                .find()
                .projection(new Document("_id", 1).append("profileId", 1).append("subscriptionId", 1)
                        .append("startedAt", 1))
                .into(new ArrayList<>());

        List<Incidence> incidences = new ArrayList<>();
        for (Document s : sessions) {
            String sessionId = String.valueOf(s.get("_id"));
            Long profileId = asLong(s.get("profileId"));
            Long subscriptionId = asLong(s.get("subscriptionId"));
            Instant startedAt = s.getDate("startedAt") == null ? null : s.getDate("startedAt").toInstant();
            Long accountId = profileId == null ? null : profileAccount.get(profileId);
            List<Long> candidates = accountId == null || startedAt == null ? List.of()
                    : subscriptions.values().stream()
                    .filter(x -> x.accountId() == accountId && x.covers(startedAt))
                    .map(Subscription::id).sorted().toList();

            Subscription sub = subscriptionId == null ? null : subscriptions.get(subscriptionId);
            if (sub == null) {
                incidences.add(new Incidence(sessionId, profileId, subscriptionId, startedAt,
                        "SUBSCRIPTION_NOT_FOUND", "La suscripción no existe en Oracle.", candidates));
                continue;
            }
            if (accountId == null) {
                incidences.add(new Incidence(sessionId, profileId, subscriptionId, startedAt,
                        "PROFILE_NOT_FOUND", "El perfil no existe en Oracle.", candidates));
                continue;
            }
            if (accountId != sub.accountId()) {
                incidences.add(new Incidence(sessionId, profileId, subscriptionId, startedAt,
                        "ACCOUNT_MISMATCH", "Perfil de la cuenta " + accountId + " y suscripción de la cuenta "
                        + sub.accountId() + ".", candidates));
                continue;
            }
            if (startedAt != null && !sub.covers(startedAt)) {
                boolean coveredAsLocalTime = sub.covers(startedAt.minus(LOCAL_OFFSET))
                        || sub.covers(startedAt.plus(LOCAL_OFFSET));
                incidences.add(new Incidence(sessionId, profileId, subscriptionId, startedAt,
                        "OUTSIDE_SUBSCRIPTION_WINDOW",
                        "Inicio fuera de [" + sub.startsAt() + ", " + sub.endsAt() + ")"
                                + (coveredAsLocalTime ? "; quedaría dentro si la fecha se interpreta en hora local (UTC-5)." : "."),
                        candidates));
            }
        }

        Map<String, Long> byType = incidences.stream()
                .collect(Collectors.groupingBy(Incidence::type, TreeMap::new, Collectors.counting()));
        log.info("Historical reference audit (read-only): sessions={}, oracleSubscriptions={}, oracleProfiles={}, incidences={}, byType={}",
                sessions.size(), subscriptions.size(), profileAccount.size(), incidences.size(), byType);

        writeReport(sessions.size(), subscriptions.size(), profileAccount.size(), byType, incidences);
    }

    private static void writeReport(int sessions, int subs, int profiles, Map<String, Long> byType,
                                    List<Incidence> incidences) throws IOException {
        StringBuilder md = new StringBuilder();
        md.append("# Auditoría de referencias históricas Oracle ↔ MongoDB (solo lectura)\n\n");
        md.append("- Generado: ").append(Instant.now()).append("\n");
        md.append("- Sesiones revisadas: ").append(sessions).append("\n");
        md.append("- Suscripciones Oracle: ").append(subs).append("\n");
        md.append("- Perfiles Oracle: ").append(profiles).append("\n");
        md.append("- Incidencias: ").append(incidences.size()).append(" ").append(byType).append("\n\n");
        if (!incidences.isEmpty()) {
            md.append("| Sesión | Perfil | Suscripción | Inicio (UTC) | Tipo | Detalle | Candidatas misma cuenta |\n");
            md.append("|---|---|---|---|---|---|---|\n");
            for (Incidence i : incidences) {
                md.append("| `").append(i.sessionId()).append("` | ").append(i.profileId()).append(" | ")
                        .append(i.subscriptionId()).append(" | ").append(i.startedAt()).append(" | ")
                        .append(i.type()).append(" | ").append(i.detail()).append(" | ")
                        .append(i.candidates()).append(" |\n");
            }
        }
        Path out = Path.of("target", "audit", "referencias-historicas.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, md.toString(), StandardCharsets.UTF_8);
    }

    private static Instant utc(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime().toInstant(ZoneOffset.UTC);
    }

    private static Long asLong(Object value) {
        return value instanceof Number n ? n.longValue() : null;
    }
}
