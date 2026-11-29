package co.edu.icesi.cineconecta.config;

import com.mongodb.MongoClientSettings;
import com.mongodb.WriteConcern;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static org.junit.jupiter.api.Assertions.*;

class MongoAtlasConfigTest {

    @Test
    void resolvesCineconectaWhenAtlasSrvUriOmitsDatabasePath() {
        String atlasWithoutDb = "mongodb+srv://app_user:secret@cluster0.abcde.mongodb.net/?retryWrites=true&w=majority";
        assertEquals("cineconecta", MongoAtlasConfig.resolveDatabaseName(null, atlasWithoutDb, "cineconecta"));
    }

    @Test
    void preservesDatabaseFromUriOrExplicitProperty() {
        String atlasWithDb = "mongodb+srv://app_user:secret@cluster0.abcde.mongodb.net/cineconecta_qa?retryWrites=true";
        assertEquals("cineconecta_qa", MongoAtlasConfig.resolveDatabaseName(null, atlasWithDb, "cineconecta"));
        assertEquals("cineconecta_override", MongoAtlasConfig.resolveDatabaseName("cineconecta_override", atlasWithDb, "cineconecta"));
    }

    @Test
    void enablesMajorityWriteConcernAndSrvTimeoutsOnAtlasUri() {
        String atlasUri = "mongodb+srv://app_user:secret@cluster0.abcde.mongodb.net/cineconecta";
        MongoClientSettings.Builder builder = MongoClientSettings.builder();
        new MongoTimeoutConfig().mongoTimeouts(3000, 3000, 5000).customize(builder);
        new MongoAtlasConfig().mongoAtlasCustomizer(atlasUri, new MockEnvironment()).customize(builder);

        MongoClientSettings settings = builder.build();
        assertTrue(settings.getRetryWrites());
        assertTrue(settings.getRetryReads());
        assertEquals(WriteConcern.MAJORITY, settings.getWriteConcern());
        assertEquals(8000, settings.getClusterSettings().getServerSelectionTimeout(MILLISECONDS));
        assertEquals(8000, settings.getSocketSettings().getConnectTimeout(MILLISECONDS));
        assertEquals(10000, settings.getSocketSettings().getReadTimeout(MILLISECONDS));
    }

    @Test
    void keepsFastLocalTimeoutsForLoopbackMongo() {
        String localUri = "mongodb://localhost:27017/cineconecta";
        MongoClientSettings.Builder builder = MongoClientSettings.builder();
        new MongoTimeoutConfig().mongoTimeouts(3000, 3000, 5000).customize(builder);
        new MongoAtlasConfig().mongoAtlasCustomizer(localUri, new MockEnvironment()).customize(builder);

        MongoClientSettings settings = builder.build();
        assertEquals(3000, settings.getClusterSettings().getServerSelectionTimeout(MILLISECONDS));
        assertEquals(3000, settings.getSocketSettings().getConnectTimeout(MILLISECONDS));
        assertEquals(5000, settings.getSocketSettings().getReadTimeout(MILLISECONDS));
    }
}
