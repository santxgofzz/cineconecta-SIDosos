package co.edu.icesi.cineconecta.report;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ConsumptionReportService {
    // Oracle IN lists are chunked below the 1,000-expression limit.
    private static final int ORACLE_ID_BATCH_SIZE = 900;
    private static final List<String> STANDARD_TYPES = List.of("Película", "Serie", "Documental");

    private final MongoConsumptionReportRepository mongo;
    private final HistoricalPlanReportRepository oracle;
    private final ZoneId reportZone;

    public ConsumptionReportService(
            MongoConsumptionReportRepository mongo,
            HistoricalPlanReportRepository oracle,
            @Value("${cineconecta.report.time-zone:America/Bogota}") String reportTimeZone) {
        this.mongo = mongo;
        this.oracle = oracle;
        this.reportZone = ZoneId.of(reportTimeZone);
    }

    /**
     * Filtra por día civil de la zona configurada; Mongo guarda instantes BSON UTC.
     * El plan se resuelve desde la suscripción guardada en cada sesión.
     */
    public ConsumptionReport generate(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde) || LocalDate.MAX.equals(hasta)) {
            throw new IllegalArgumentException("El rango de fechas no es válido.");
        }

        final List<SubscriptionConsumptionBucket> buckets;
        try {
            var desdeIncluido = desde.atStartOfDay(reportZone).toInstant();
            var hastaExclusivo = hasta.plusDays(1).atStartOfDay(reportZone).toInstant();
            buckets = mongo.summarizeBySubscriptionAndType(desdeIncluido, hastaExclusivo);
        } catch (DateTimeException ex) {
            throw new IllegalArgumentException("El rango de fechas está fuera del intervalo admitido.", ex);
        }
        if (buckets.isEmpty()) return emptyReport();

        List<Long> subscriptionIds = buckets.stream()
                .map(SubscriptionConsumptionBucket::subscriptionId)
                .distinct()
                .sorted()
                .toList();
        Map<Long, HistoricalSubscriptionPlan> historicalPlans = findPlansInBatches(subscriptionIds);

        Map<ReportGroupKey, MutableConsumption> grouped = new HashMap<>();
        Map<Long, String> planNames = new HashMap<>();
        Map<Long, Set<Long>> profilesByPlan = new HashMap<>();
        Set<Long> allProfiles = new HashSet<>();
        Set<Long> subscriptionsWithoutPlan = new HashSet<>();
        for (SubscriptionConsumptionBucket bucket : buckets) {
            HistoricalSubscriptionPlan plan = historicalPlans.get(bucket.subscriptionId());
            ReportGroupKey key = plan == null
                    ? new ReportGroupKey(null, bucket.subscriptionId(), bucket.contentType())
                    : new ReportGroupKey(plan.planId(), null, bucket.contentType());
            MutableConsumption total = grouped.computeIfAbsent(key, ignored -> new MutableConsumption());
            total.sessions += bucket.sessionCount();
            total.watchedSeconds += bucket.watchedSeconds();
            total.profileIds.addAll(bucket.profileIds());
            allProfiles.addAll(bucket.profileIds());

            if (plan == null) {
                subscriptionsWithoutPlan.add(bucket.subscriptionId());
            } else {
                planNames.put(plan.planId(), plan.planName());
                profilesByPlan.computeIfAbsent(plan.planId(), ignored -> new HashSet<>()).addAll(bucket.profileIds());
            }
        }

        List<ConsumptionReportRow> rows = grouped.entrySet().stream()
                .map(entry -> toRow(entry.getKey(), entry.getValue(), planNames))
                .sorted(Comparator.comparing(ConsumptionReportRow::nombrePlan, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(ConsumptionReportRow::tipoContenido))
                .toList();
        return summarize(rows, allProfiles.size(), subscriptionsWithoutPlan.size(), planNames, profilesByPlan);
    }

    private Map<Long, HistoricalSubscriptionPlan> findPlansInBatches(List<Long> subscriptionIds) {
        Map<Long, HistoricalSubscriptionPlan> plans = new HashMap<>();
        for (int offset = 0; offset < subscriptionIds.size(); offset += ORACLE_ID_BATCH_SIZE) {
            int end = Math.min(offset + ORACLE_ID_BATCH_SIZE, subscriptionIds.size());
            oracle.findPlans(subscriptionIds.subList(offset, end))
                    .forEach(plan -> plans.put(plan.subscriptionId(), plan));
        }
        return plans;
    }

    private static ConsumptionReport summarize(List<ConsumptionReportRow> rows, long distinctProfiles,
                                               long unresolvedSubscriptions, Map<Long, String> planNames,
                                               Map<Long, Set<Long>> profilesByPlan) {
        long totalSessions = rows.stream().mapToLong(ConsumptionReportRow::sesiones).sum();
        long totalSeconds = rows.stream().mapToLong(ConsumptionReportRow::segundosConsumidos).sum();
        Map<String, Long> secondsByType = new HashMap<>();
        Map<Long, Long> secondsByPlan = new HashMap<>();
        Map<Long, Map<String, Long>> secondsByPlanType = new HashMap<>();
        for (ConsumptionReportRow row : rows) {
            secondsByType.merge(row.tipoContenido(), row.segundosConsumidos(), Long::sum);
            if (row.planId() != null) {
                secondsByPlan.merge(row.planId(), row.segundosConsumidos(), Long::sum);
                secondsByPlanType.computeIfAbsent(row.planId(), ignored -> new HashMap<>())
                        .merge(row.tipoContenido(), row.segundosConsumidos(), Long::sum);
            }
        }

        String topType = secondsByType.entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry::getKey, String.CASE_INSENSITIVE_ORDER))
                .map(Map.Entry::getKey).findFirst().orElse(null);
        String topPlan = secondsByPlan.entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed()
                        .thenComparing(entry -> planNames.getOrDefault(entry.getKey(), "Plan " + entry.getKey()),
                                String.CASE_INSENSITIVE_ORDER))
                .map(entry -> planNames.getOrDefault(entry.getKey(), "Plan " + entry.getKey()))
                .findFirst().orElse(null);

        List<String> chartTypes = chartTypes(rows);
        long maxTypeSeconds = secondsByPlanType.values().stream().flatMap(map -> map.values().stream())
                .mapToLong(Long::longValue).max().orElse(0L);
        List<ConsumptionPlanChart> planCharts = secondsByPlanType.keySet().stream()
                .sorted(Comparator.comparing(id -> planNames.getOrDefault(id, "Plan " + id),
                        String.CASE_INSENSITIVE_ORDER))
                .map(planId -> new ConsumptionPlanChart(
                        planNames.getOrDefault(planId, "Plan " + planId),
                        chartTypes.stream().map(type -> bar(type,
                                secondsByPlanType.get(planId).getOrDefault(type, 0L), maxTypeSeconds, typeCss(type)))
                                .toList()))
                .toList();

        long maxTypeTotal = secondsByType.values().stream().mapToLong(Long::longValue).max().orElse(0L);
        List<ConsumptionBar> typeBars = chartTypes(rows).stream()
                .map(type -> bar(type, secondsByType.getOrDefault(type, 0L), maxTypeTotal, typeCss(type)))
                .toList();

        long maxProfiles = profilesByPlan.values().stream().mapToLong(Set::size).max().orElse(0L);
        List<ConsumptionProfileBar> profileBars = profilesByPlan.entrySet().stream()
                .sorted(Comparator.comparing(entry -> planNames.getOrDefault(entry.getKey(), "Plan " + entry.getKey()),
                        String.CASE_INSENSITIVE_ORDER))
                .map(entry -> new ConsumptionProfileBar(
                        planNames.getOrDefault(entry.getKey(), "Plan " + entry.getKey()),
                        entry.getValue().size(), percent(entry.getValue().size(), maxProfiles)))
                .toList();

        return new ConsumptionReport(rows, totalSessions, totalSeconds, distinctProfiles, topType, topPlan,
                unresolvedSubscriptions, planCharts, typeBars, profileBars);
    }

    private static List<String> chartTypes(List<ConsumptionReportRow> rows) {
        LinkedHashSet<String> types = new LinkedHashSet<>(STANDARD_TYPES);
        rows.stream().map(ConsumptionReportRow::tipoContenido)
                .filter(type -> !STANDARD_TYPES.contains(type))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .forEach(types::add);
        return List.copyOf(types);
    }

    private static ConsumptionBar bar(String type, long seconds, long maxSeconds, String cssClass) {
        BigDecimal minutes = ConsumptionReport.minutos(seconds);
        return new ConsumptionBar(type, minutes, ConsumptionReport.formatMinutes(minutes),
                percent(seconds, maxSeconds), cssClass);
    }

    private static String typeCss(String type) {
        return switch (type) {
            case "Película" -> "movie";
            case "Serie" -> "series";
            case "Documental" -> "documentary";
            default -> "other";
        };
    }

    private static int percent(long value, long max) {
        if (value <= 0 || max <= 0) return 0;
        return (int) Math.max(0, Math.min(100,
                BigDecimal.valueOf(value).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(max), 0, RoundingMode.HALF_UP).longValue()));
    }

    private static ConsumptionReportRow toRow(
            ReportGroupKey key, MutableConsumption total, Map<Long, String> planNames) {
        String planName = key.planId() == null
                ? "Sin plan histórico (suscripción " + key.missingSubscriptionId() + ")"
                : planNames.getOrDefault(key.planId(), "Plan " + key.planId());
        return new ConsumptionReportRow(
                key.planId(), planName, ConsumptionReportRow.typeLabel(key.contentType()), total.sessions,
                total.watchedSeconds, total.profileIds.size());
    }

    private static ConsumptionReport emptyReport() {
        return new ConsumptionReport(List.of(), 0, 0, 0, null, null, 0,
                List.of(), List.of(), List.of());
    }

    private record ReportGroupKey(Long planId, Long missingSubscriptionId, String contentType) {}

    private static final class MutableConsumption {
        private long sessions;
        private long watchedSeconds;
        private final Set<Long> profileIds = new HashSet<>();
    }
}
