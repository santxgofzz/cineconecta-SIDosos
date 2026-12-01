package co.edu.icesi.cineconecta.persistence.mongo.repository;

import co.edu.icesi.cineconecta.common.resilience.TransientRetry;
import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingProgressDocument;
import co.edu.icesi.cineconecta.persistence.mongo.document.ViewingSessionDocument;
import co.edu.icesi.cineconecta.playback.ProgressService;
import com.mongodb.client.MongoClients;
import com.mongodb.ConnectionString;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.repository.support.MongoRepositoryFactory;
import org.springframework.data.repository.core.support.RepositoryComposition.RepositoryFragments;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@EnabledIfEnvironmentVariable(named = "RUN_PLAYBACK_MONGO_IT", matches = "true")
class ProgressRecoveryMongoTest {
    private static MongoRepositoryFactory factory(MongoTemplate mongo) {
        return new MongoRepositoryFactory(mongo);
    }
    private static MongoTemplate scoped(com.mongodb.client.MongoClient client, String uri, String prefix) {
        var context = new org.springframework.data.mongodb.core.mapping.MongoMappingContext() {
            @Override
            protected <T> org.springframework.data.mongodb.core.mapping.BasicMongoPersistentEntity<T>
                    createPersistentEntity(org.springframework.data.util.TypeInformation<T> type) {
                return new org.springframework.data.mongodb.core.mapping.BasicMongoPersistentEntity<T>(type) {
                    @Override public String getCollection() { return prefix + super.getCollection(); }
                };
            }
        };
        var conversions = new org.springframework.data.mongodb.core.convert.MongoCustomConversions(java.util.List.of());
        context.setSimpleTypeHolder(conversions.getSimpleTypeHolder());
        context.afterPropertiesSet();
        var database = new org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory(client,
                new ConnectionString(uri).getDatabase());
        var converter = new org.springframework.data.mongodb.core.convert.MappingMongoConverter(
                new org.springframework.data.mongodb.core.convert.DefaultDbRefResolver(database), context);
        converter.setCustomConversions(conversions);
        converter.afterPropertiesSet();
        return new MongoTemplate(database, converter);
    }

    @Test
    void simultaneousStartsAcrossIndependentClientsLeaveOneOpenSessionAndRecoverItsProgress() throws Exception {
        String uri = System.getenv("MONGO_URI");
        String prefix = "test_concurrent_" + UUID.randomUUID().toString().replace("-", "") + "_";
        try (var client1 = MongoClients.create(uri); var client2 = MongoClients.create(uri)) {
            var first = scoped(client1, uri, prefix);
            var second = scoped(client2, uri, prefix);
            var executor = java.util.concurrent.Executors.newFixedThreadPool(8);
            try {
                first.indexOps(ViewingSessionDocument.class).createIndex(new Index()
                        .on("profileId", Sort.Direction.ASC).on("unitKey", Sort.Direction.ASC).unique()
                        .partial(org.springframework.data.mongodb.core.index.PartialIndexFilter.of(
                                org.springframework.data.mongodb.core.query.Criteria.where("open").is(true))));
                first.indexOps(ViewingProgressDocument.class).createIndex(new Index()
                        .on("profileId", Sort.Direction.ASC).on("unitKey", Sort.Direction.ASC).unique());
                var barrier = new java.util.concurrent.CyclicBarrier(8);
                var tasks = new java.util.ArrayList<java.util.concurrent.Callable<Boolean>>();
                for (int i = 0; i < 8; i++) {
                    var mongo = i % 2 == 0 ? first : second;
                    tasks.add(() -> {
                        var factory = factory(mongo);
                        var sessions = factory.getRepository(ViewingSessionRepository.class,
                                RepositoryFragments.just(new ViewingSessionStoreImpl(mongo)));
                        var progress = factory.getRepository(ViewingProgressRepository.class,
                                RepositoryFragments.just(new ViewingProgressStoreImpl(mongo)));
                        var retry = new TransientRetry(3, 0);
                        var authorization = mock(co.edu.icesi.cineconecta.playback.PlaybackAuthorizationService.class);
                        var content = new co.edu.icesi.cineconecta.integration.CatalogEntry(
                                "movie", "movie", "Test", "published", 0, 1000, null);
                        when(authorization.authorize(anyLong(), anyLong(), anyString(), isNull(), any()))
                                .thenReturn(new co.edu.icesi.cineconecta.playback.PlaybackGrant(
                                        null, 1L, content, null, "movie", "Test", 1000));
                        var service = new co.edu.icesi.cineconecta.playback.PlaybackService(authorization,
                                mock(co.edu.icesi.cineconecta.integration.ProfileGuard.class), sessions,
                                new ProgressService(progress, sessions, retry), retry, java.time.Clock.systemUTC(), 3);
                        barrier.await(15, java.util.concurrent.TimeUnit.SECONDS);
                        try {
                            service.start(1L, 15L, "movie", null);
                            return true;
                        } catch (co.edu.icesi.cineconecta.common.error.ApiException conflict) {
                            assertEquals("SESSION_CONFLICT", conflict.code());
                            return false;
                        }
                    });
                }
                var results = executor.invokeAll(tasks, 45, java.util.concurrent.TimeUnit.SECONDS);
                int success = 0;
                for (var result : results) if (result.get()) success++;
                assertTrue(success > 0);
                var factory = factory(first);
                var sessions = factory.getRepository(ViewingSessionRepository.class,
                        RepositoryFragments.just(new ViewingSessionStoreImpl(first)));
                var open = sessions.findByProfileIdAndUnitKeyAndEndedAtIsNull(15L, "movie");
                assertEquals(1, open.size());
                var progress = factory.getRepository(ViewingProgressRepository.class,
                        RepositoryFragments.just(new ViewingProgressStoreImpl(first)));
                new ProgressService(progress, sessions, new TransientRetry(3, 0)).recoverFromLatestSession(15L, "movie");
                assertEquals(open.getFirst().getId(), progress.findByProfileIdAndUnitKey(15L, "movie").orElseThrow().getLastSessionId());
            } finally {
                executor.shutdownNow();
                executor.awaitTermination(15, java.util.concurrent.TimeUnit.SECONDS);
                first.dropCollection(ViewingSessionDocument.class);
                first.dropCollection(ViewingProgressDocument.class);
            }
        }
    }

    @Test
    void recoveryCannotUndoDurationReconciliationButNewSeekCanMoveBackwards() {
        // Each run owns disposable collections; application collections are never changed.
        String uri = System.getenv("MONGO_URI");
        String prefix = "test_recovery_" + UUID.randomUUID().toString().replace("-", "") + "_";
        try (var client = MongoClients.create(uri)) {
            var mongo = scoped(client, uri, prefix);
            try {
                mongo.indexOps(ViewingProgressDocument.class).createIndex(new Index()
                        .on("profileId", Sort.Direction.ASC).on("unitKey", Sort.Direction.ASC).unique());
                var repo = factory(mongo).getRepository(ViewingProgressRepository.class,
                        RepositoryFragments.just(new ViewingProgressStoreImpl(mongo)));
                var service = new ProgressService(repo, new TransientRetry(3, 0));
                var session = new ViewingSessionDocument("session", 15L, 1L, "movie", null,
                        "movie", "movie", Instant.parse("2026-11-30T12:00:00Z"), 5100, 7200);
                session.setLastEventSeq(4);
                service.record(session);
                var original = repo.findByProfileIdAndUnitKey(15L, "movie").orElseThrow();
                service.reconcile(original, 3600);
                service.record(session); // replay/recovery of the same persisted event
                var recovered = repo.findByProfileIdAndUnitKey(15L, "movie").orElseThrow();
                assertTrue(recovered.isCompleted());
                assertEquals(3600, recovered.getLastPositionSeconds());
                session.setLastEventSeq(5);
                session.setLastPositionSeconds(120);
                service.record(session);
                assertEquals(120, repo.findByProfileIdAndUnitKey(15L, "movie").orElseThrow().getLastPositionSeconds());
            } finally {
                mongo.dropCollection(ViewingProgressDocument.class);
            }
        }
    }
}
