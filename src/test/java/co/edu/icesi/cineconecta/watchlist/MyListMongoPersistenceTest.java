package co.edu.icesi.cineconecta.watchlist;

import co.edu.icesi.cineconecta.admin.AdminCatalogService;
import co.edu.icesi.cineconecta.admin.CatalogInput;
import co.edu.icesi.cineconecta.common.resilience.TransientRetry;
import co.edu.icesi.cineconecta.config.MongoActivityIndexes;
import co.edu.icesi.cineconecta.integration.AccountDataGateway;
import co.edu.icesi.cineconecta.integration.MongoCatalogGateway;
import co.edu.icesi.cineconecta.integration.ProfileAccess;
import co.edu.icesi.cineconecta.integration.ProfileGuard;
import co.edu.icesi.cineconecta.persistence.mongo.document.MyListItemDocument;
import co.edu.icesi.cineconecta.persistence.mongo.repository.ContentRepository;
import co.edu.icesi.cineconecta.persistence.mongo.repository.MyListRepository;
import com.mongodb.ConnectionString;
import com.mongodb.client.MongoClients;
import jakarta.validation.Validation;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.repository.support.MongoRepositoryFactory;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MyListMongoPersistenceTest {
    private static final Instant NOW = Instant.parse("2026-11-25T15:00:00Z");

    @Test
    void bsonDocumentMatchesStrictJsonSchemaTypes() {
        MongoMappingContext ctx = new MongoMappingContext();
        MappingMongoConverter converter = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, ctx);
        ctx.setSimpleTypeHolder(converter.getCustomConversions().getSimpleTypeHolder());
        ctx.afterPropertiesSet();
        converter.afterPropertiesSet();

        MyListItemDocument entity = new MyListItemDocument(15L, "CNT-001", NOW);
        Document raw = new Document("_id", new ObjectId());
        converter.write(entity, raw);

        assertThat(raw.get("_id")).isInstanceOf(ObjectId.class);
        assertThat(raw.get("profileId")).isInstanceOf(Long.class).isEqualTo(15L);
        assertThat(raw.get("contentId")).isEqualTo("CNT-001");
        assertThat(raw.get("addedAt")).isInstanceOf(Date.class).isEqualTo(Date.from(NOW));
    }

    @Test
    void persistsAcrossClientsPreventsDuplicatesIsolatesProfilesAndPreservesRetiredOnMongoOrAtlas() {
        String uri = Optional.ofNullable(System.getenv("CINE_MONGO_TEST_URI"))
                .filter(s -> !s.isBlank())
                .orElseGet(() -> System.getenv("CINE_CATALOG_TEST_URI"));
        Assumptions.assumeTrue(uri != null && !uri.isBlank(),
                "Define CINE_MONGO_TEST_URI (local o MongoDB Atlas cineconecta_test_*) para ejecutar contra MongoDB real.");

        String dbName = Optional.ofNullable(new ConnectionString(uri).getDatabase())
                .filter(d -> d.startsWith("cineconecta_test_"))
                .orElse(null);
        Assumptions.assumeTrue(dbName != null, "Usa una base aislada con prefijo cineconecta_test_*.");

        long profileA = 90015L;
        long profileB = 90016L;
        AccountDataGateway oracle = mock(AccountDataGateway.class);
        when(oracle.findProfile(profileA)).thenReturn(Optional.of(new ProfileAccess(profileA, 1L, 18, true)));
        when(oracle.findProfile(profileB)).thenReturn(Optional.of(new ProfileAccess(profileB, 1L, 12, true)));
        ProfileGuard guard = new ProfileGuard(oracle);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

        String createdContentId = null;
        try (var clientA = MongoClients.create(uri);
             var clientB = MongoClients.create(uri);
             var validation = Validation.buildDefaultValidatorFactory()) {

            MongoTemplate mongoA = new MongoTemplate(clientA, dbName);
            MongoTemplate mongoB = new MongoTemplate(clientB, dbName);
            new MongoActivityIndexes(mongoA).run(new DefaultApplicationArguments());

            var repoFactoryA = new MongoRepositoryFactory(mongoA);
            var repoFactoryB = new MongoRepositoryFactory(mongoB);

            var admin = new AdminCatalogService(repoFactoryA.getRepository(ContentRepository.class),
                    mongoA, validation.getValidator(), clock);
            var deviceA = new MyListService(repoFactoryA.getRepository(MyListRepository.class),
                    new MongoCatalogGateway(mongoA), guard, new TransientRetry(2, 0), clock);
            var deviceB = new MyListService(repoFactoryB.getRepository(MyListRepository.class),
                    new MongoCatalogGateway(mongoB), guard, new TransientRetry(2, 0), clock);

            createdContentId = admin.publish(admin.create(sampleMovie()).id()).id();

            // Alta en cliente A, duplicado bloqueado y lectura inmediata desde cliente B independiente.
            assertThat(deviceA.add(1L, profileA, createdContentId).created()).isTrue();
            assertThat(deviceB.add(1L, profileA, createdContentId).created()).isFalse();
            assertThat(deviceB.status(1L, profileA, createdContentId).inList()).isTrue();

            // Independencia por perfil en MongoDB.
            assertThat(deviceB.list(1L, profileB)).isEmpty();
            assertThat(deviceB.add(1L, profileB, createdContentId).created()).isTrue();

            // Al retirar el contenido del catálogo, la referencia persiste en ambos perfiles como RETIRED.
            admin.retire(createdContentId);
            String targetId = createdContentId;
            assertThat(deviceB.list(1L, profileA).stream().filter(i -> i.contentId().equals(targetId)))
                    .singleElement()
                    .satisfies(item -> {
                        assertThat(item.available()).isFalse();
                        assertThat(item.availability()).isEqualTo(MyListEntryView.RETIRED);
                    });

            // Quitar en profileA no toca profileB.
            assertThat(deviceA.remove(1L, profileA, createdContentId)).isTrue();
            assertThat(deviceB.status(1L, profileA, createdContentId).inList()).isFalse();
            assertThat(deviceB.status(1L, profileB, createdContentId).inList()).isTrue();
        } finally {
            if (createdContentId != null) {
                try (var cleanup = MongoClients.create(uri)) {
                    var db = cleanup.getDatabase(dbName);
                    db.getCollection("my_list").deleteMany(new Document("contentId", createdContentId));
                    db.getCollection("contents").deleteOne(new Document("_id", createdContentId));
                }
            }
        }
    }

    private static CatalogInput sampleMovie() {
        return new CatalogInput("movie", "Prueba persistencia Mi lista", "Sinopsis", 2025,
                List.of("Drama"), List.of("CO"), List.of("es"), List.of(), 12,
                "https://example.org/covers/mylist.jpg", 5400, "Dirección",
                List.of(new CatalogInput.CastMember("Actriz", "Protagonista")), null, null, null, null);
    }
}
