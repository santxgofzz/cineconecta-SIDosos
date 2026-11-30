package co.edu.icesi.cineconecta.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Permite que cada integrante se conecte con su usuario Oracle propio (permisos mínimos)
 * apuntando al esquema dueño compartido (por ejemplo {@code CINECONECTA_OWNER}) mediante {@code ORACLE_SCHEMA}.
 */
@Configuration(proxyBeanMethods = false)
public class OracleSchemaConfig {
    private static final Pattern VALID_SCHEMA = Pattern.compile("^[A-Za-z][A-Za-z0-9_$#]{0,127}$");

    public static String normalizeSchema(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        if (!VALID_SCHEMA.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(
                    "ORACLE_SCHEMA contiene caracteres inválidos para un identificador Oracle.");
        }
        return trimmed.toUpperCase(Locale.ROOT);
    }

    @Bean
    @ConditionalOnClass(HikariDataSource.class)
    static BeanPostProcessor oracleCurrentSchemaDataSourcePostProcessor(Environment environment) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof HikariDataSource hikari) {
                    String schema = normalizeSchema(environment.getProperty("cineconecta.oracle.schema", ""));
                    if (!schema.isEmpty()) {
                        String existing = hikari.getConnectionInitSql();
                        if (existing == null || existing.isBlank()) {
                            hikari.setConnectionInitSql("ALTER SESSION SET CURRENT_SCHEMA = " + schema);
                        }
                    }
                }
                return bean;
            }
        };
    }

    @Bean
    @ConditionalOnClass(HibernatePropertiesCustomizer.class)
    static HibernatePropertiesCustomizer oracleHibernateDefaultSchemaCustomizer(Environment environment) {
        return properties -> {
            String schema = normalizeSchema(environment.getProperty("cineconecta.oracle.schema", ""));
            if (!schema.isEmpty()) {
                properties.putIfAbsent("hibernate.default_schema", schema);
            }
        };
    }
}
