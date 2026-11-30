package co.edu.icesi.cineconecta.report;

import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingSessionDocument;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MongoConsumptionReportRepositoryTest {
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void mapsMongoAggregateResultsAndReadsTheActivityCollection() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        Document result = new Document("subscriptionId", 77L)
                .append("contentType", "series")
                .append("sessionCount", 3L)
                .append("watchedSeconds", 3600L)
                .append("profileIds", List.of(15L, 16L));
        when(mongo.aggregate(any(Aggregation.class), eq(ViewingSessionDocument.COLLECTION), eq(Document.class)))
                .thenReturn(new AggregationResults(List.of(result), new Document()));
        MongoConsumptionReportRepository repository = new MongoConsumptionReportRepository(mongo);

        List<SubscriptionConsumptionBucket> buckets = repository.summarizeBySubscriptionAndType(
                Instant.parse("2026-11-01T05:00:00Z"), Instant.parse("2026-12-01T05:00:00Z"));

        ArgumentCaptor<Aggregation> aggregation = ArgumentCaptor.forClass(Aggregation.class);
        verify(mongo).aggregate(aggregation.capture(), eq("viewing_sessions"), eq(Document.class));
        assertEquals(3, aggregation.getValue().getPipeline().getOperations().size());
        List<Document> pipeline = aggregation.getValue().toPipeline(Aggregation.DEFAULT_CONTEXT);
        Document match = (Document) pipeline.get(0).get("$match");
        Document startedAt = (Document) match.get("startedAt");
        assertEquals(Date.from(Instant.parse("2026-11-01T05:00:00Z")), startedAt.get("$gte"));
        assertEquals(Date.from(Instant.parse("2026-12-01T05:00:00Z")), startedAt.get("$lt"));
        assertEquals(1, buckets.size());
        assertEquals(77, buckets.get(0).subscriptionId());
        assertEquals("series", buckets.get(0).contentType());
        assertEquals(3, buckets.get(0).sessionCount());
        assertEquals(3600, buckets.get(0).watchedSeconds());
        assertEquals(2, buckets.get(0).profileIds().size());
    }
}
