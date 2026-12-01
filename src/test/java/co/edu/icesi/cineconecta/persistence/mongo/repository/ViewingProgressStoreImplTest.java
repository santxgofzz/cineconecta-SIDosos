package co.edu.icesi.cineconecta.persistence.mongo.repository;

import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingProgressDocument;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ViewingProgressStoreImplTest {

    @Test
    void upsertRequiresMonotonicSeqForSameSessionAndDeterministicOrderAcrossSessions() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        ViewingProgressStoreImpl store = new ViewingProgressStoreImpl(mongo);

        Instant ts = Instant.parse("2026-11-29T18:00:00Z");
        ViewingProgressDocument progress = ViewingProgressDocument.of(
                15L, "CNT-001", null, "CNT-001", 240, false, ts, "SES-B", 7);

        store.upsert(progress);

        ArgumentCaptor<Query> queryCaptor = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<Update> updateCaptor = ArgumentCaptor.forClass(Update.class);
        verify(mongo).upsert(queryCaptor.capture(), updateCaptor.capture(), eq(ViewingProgressDocument.class));

        String queryText = queryCaptor.getValue().getQueryObject().toString();
        assertTrue(queryText.contains("lastEventSeq"), "Same-session filter must constrain lastEventSeq");
        assertFalse(queryText.contains("$lte"), "A duplicate event must preserve catalog reconciliation");
        assertTrue(queryText.contains("$lt"), "Cross-session filter must enforce < lastActivityAt / tie-break");
        assertTrue(queryText.contains("SES-B"), "Filter must include session identifier");

        Document setDoc = updateCaptor.getValue().getUpdateObject().get("$set", Document.class);
        assertNotNull(setDoc);
        assertEquals(7, setDoc.getInteger("lastEventSeq"));
        assertEquals(240, setDoc.getInteger("lastPositionSeconds"));
        assertEquals("SES-B", setDoc.getString("lastSessionId"));
    }
}
