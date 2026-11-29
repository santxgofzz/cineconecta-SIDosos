package co.edu.icesi.cineconecta.config;

import com.mongodb.ConnectionString;
import com.mongodb.WriteConcern;
import com.mongodb.client.MongoClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.mongo.MongoClientSettingsBuilderCustomizer;
import org.springframework.boot.autoconfigure.mongo.MongoProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.util.StringUtils;

import java.util.Locale;

import static java.util.concurrent.TimeUnit.MILLISECONDS;

/**
 * Ajustes para operar contra MongoDB Atlas (mongodb+srv) y contenedores locales:
 * evita caer por accidente en la base "test" si la URI de Atlas no trae ruta de BD,
 * y activa escritura confirmada por mayoría en clústeres remotos.
 */
@Configuration
public class MongoAtlasConfig {

    @Bean
    @Order(10)
    MongoClientSettingsBuilderCustomizer mongoAtlasCustomizer(
            @Value("${spring.data.mongodb.uri:}") String uri,
            Environment env) {
        return builder -> {
            builder.retryWrites(true).retryReads(true);
            if (isAtlasOrSrvUri(uri)) {
                if (!hasExplicitWriteConcern(uri)) {
                    builder.writeConcern(WriteConcern.MAJORITY);
                }
                if (!env.containsProperty("cineconecta.mongo.server-selection-timeout-ms")) {
                    builder.applyToClusterSettings(c -> c.serverSelectionTimeout(8000, MILLISECONDS))
                            .applyToConnectionPoolSettings(p -> p.maxWaitTime(8000, MILLISECONDS));
                }
                if (!env.containsProperty("cineconecta.mongo.connect-timeout-ms")) {
                    builder.applyToSocketSettings(s -> s.connectTimeout(8000, MILLISECONDS));
                }
                if (!env.containsProperty("cineconecta.mongo.read-timeout-ms")) {
                    builder.applyToSocketSettings(s -> s.readTimeout(10000, MILLISECONDS));
                }
            }
        };
    }

    @Bean
    @ConditionalOnBean(MongoClient.class)
    @ConditionalOnMissingBean(MongoDatabaseFactory.class)
    MongoDatabaseFactory mongoDatabaseFactory(
            MongoClient mongoClient,
            MongoProperties properties,
            @Value("${cineconecta.mongo.default-database:cineconecta}") String defaultDatabase) {
        String dbName = resolveDatabaseName(properties.getDatabase(), properties.getUri(), defaultDatabase);
        return new SimpleMongoClientDatabaseFactory(mongoClient, dbName);
    }

    static String resolveDatabaseName(String configuredDatabase, String uri, String fallbackDatabase) {
        if (StringUtils.hasText(configuredDatabase)) {
            return configuredDatabase.trim();
        }
        if (StringUtils.hasText(uri)) {
            String fromUri = new ConnectionString(uri.trim()).getDatabase();
            if (StringUtils.hasText(fromUri)) {
                return fromUri.trim();
            }
        }
        return StringUtils.hasText(fallbackDatabase) ? fallbackDatabase.trim() : "cineconecta";
    }

    static boolean isAtlasOrSrvUri(String uri) {
        if (!StringUtils.hasText(uri)) return false;
        String lower = uri.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith("mongodb+srv://") || lower.contains(".mongodb.net");
    }

    static boolean hasExplicitWriteConcern(String uri) {
        if (!StringUtils.hasText(uri)) return false;
        try {
            return new ConnectionString(uri.trim()).getWriteConcern() != null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
