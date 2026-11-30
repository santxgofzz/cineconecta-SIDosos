package co.edu.icesi.cineconecta.report;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Read-only verification of USER_* catalog metadata in the configured Oracle schema. */
@JdbcTest(properties = "spring.jdbc.template.query-timeout=30s")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(named = "RUN_RELATIONAL_CATALOG_ORACLE_IT", matches = "(?i)true")
class RelationalObjectCatalogOracleIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void inventoriesCurrentSchemaObjectsWithoutChangingThem() {
        String instance = jdbc.queryForObject("""
                SELECT SYS_CONTEXT('USERENV', 'DB_NAME') || '/' ||
                       SYS_CONTEXT('USERENV', 'CON_NAME')
                FROM dual
                """, String.class);
        String currentSchemaScope = jdbc.queryForObject("""
                SELECT CASE WHEN SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA') = USER
                            THEN 'CURRENT_SCHEMA_IS_SESSION_USER'
                            ELSE 'CURRENT_SCHEMA_DIFFERS_FROM_SESSION_USER' END
                FROM dual
                """, String.class);

        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM user_tables ORDER BY table_name", String.class);
        Set<String> tableSet = tables.stream().collect(Collectors.toSet());
        assertTrue(tableSet.containsAll(Set.of("ACCOUNTS", "PROFILES", "PLANS", "SUBSCRIPTIONS", "PAYMENTS")),
                "The connected schema should expose the five core CineConecta tables");

        List<Map<String, Object>> columns = jdbc.queryForList("""
                SELECT table_name, column_name, data_type, nullable
                FROM user_tab_columns ORDER BY table_name, column_id
                """);
        List<Map<String, Object>> cineConectaColumns = jdbc.queryForList("""
                SELECT table_name, column_id, column_name, data_type, data_length,
                       data_precision, data_scale, nullable
                FROM user_tab_columns
                WHERE table_name IN ('ACCOUNTS', 'PROFILES', 'PLANS', 'SUBSCRIPTIONS', 'PAYMENTS',
                                     'DM_AGE_RATINGS', 'DM_PROFILE_STATES')
                ORDER BY table_name, column_id
                """);
        List<Map<String, Object>> constraints = jdbc.queryForList("""
                SELECT constraint_type, status, validated, COUNT(*) AS object_count
                FROM user_constraints GROUP BY constraint_type, status, validated
                ORDER BY constraint_type, status, validated
                """);
        List<Map<String, Object>> businessCheckCounts = jdbc.queryForList("""
                SELECT table_name, COUNT(*) AS check_count
                FROM user_constraints
                WHERE constraint_type = 'C'
                  AND table_name IN ('ACCOUNTS', 'PROFILES', 'PLANS', 'SUBSCRIPTIONS', 'PAYMENTS',
                                     'DM_AGE_RATINGS', 'DM_PROFILE_STATES')
                  AND search_condition_vc NOT LIKE '%IS NOT NULL%'
                GROUP BY table_name ORDER BY table_name
                """);
        List<Map<String, Object>> cineConectaConstraints = jdbc.queryForList("""
                SELECT c.table_name, c.constraint_name, c.constraint_type, c.status,
                       c.validated, c.r_constraint_name, cc.position, cc.column_name,
                       c.search_condition_vc
                FROM user_constraints c
                LEFT JOIN user_cons_columns cc
                  ON cc.constraint_name = c.constraint_name
                 AND cc.table_name = c.table_name
                WHERE c.table_name IN ('ACCOUNTS', 'PROFILES', 'PLANS', 'SUBSCRIPTIONS', 'PAYMENTS',
                                       'DM_AGE_RATINGS', 'DM_PROFILE_STATES')
                ORDER BY c.table_name, c.constraint_name, cc.position
                """);
        List<String> indexes = jdbc.queryForList(
                "SELECT index_name FROM user_indexes ORDER BY index_name", String.class);
        List<Map<String, Object>> cineConectaIndexes = jdbc.queryForList("""
                SELECT i.table_name, i.index_name, i.uniqueness, i.status,
                       ic.column_position, ic.column_name, ie.column_expression
                FROM user_indexes i
                LEFT JOIN user_ind_columns ic
                  ON ic.index_name = i.index_name AND ic.table_name = i.table_name
                LEFT JOIN user_ind_expressions ie
                  ON ie.index_name = ic.index_name AND ie.table_name = ic.table_name
                 AND ie.column_position = ic.column_position
                WHERE i.table_name IN ('ACCOUNTS', 'PROFILES', 'PLANS', 'SUBSCRIPTIONS', 'PAYMENTS',
                                       'DM_AGE_RATINGS', 'DM_PROFILE_STATES')
                ORDER BY i.table_name, i.index_name, ic.column_position
                """);
        List<String> sequences = jdbc.queryForList(
                "SELECT sequence_name FROM user_sequences ORDER BY sequence_name", String.class);
        List<Map<String, Object>> visibleSequences = jdbc.queryForList("""
                SELECT CASE WHEN sequence_owner = SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA')
                            THEN 'CURRENT_SCHEMA' ELSE 'OTHER_SCHEMA' END AS owner_scope,
                       sequence_name
                FROM all_sequences
                WHERE sequence_name IN ('SEQ_ACCOUNTS', 'SEQ_PROFILES',
                                        'CC_SUBSCRIPTIONS_SEQ', 'CC_PAYMENTS_SEQ')
                ORDER BY sequence_name
                """);
        List<Map<String, Object>> visibleSynonyms = jdbc.queryForList("""
                SELECT CASE WHEN owner = SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA')
                            THEN 'CURRENT_SCHEMA' ELSE 'PUBLIC' END AS synonym_scope,
                       synonym_name,
                       CASE WHEN table_owner = SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA')
                            THEN 'CURRENT_SCHEMA' ELSE 'OTHER_SCHEMA' END AS target_scope,
                       table_name
                FROM all_synonyms
                WHERE owner IN (SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA'), 'PUBLIC')
                  AND synonym_name IN ('ACCOUNTS', 'PROFILES', 'PLANS', 'SUBSCRIPTIONS', 'PAYMENTS',
                                       'DM_AGE_RATINGS', 'DM_PROFILE_STATES', 'SEQ_ACCOUNTS',
                                       'SEQ_PROFILES', 'CC_SUBSCRIPTIONS_SEQ', 'CC_PAYMENTS_SEQ')
                ORDER BY synonym_name
                """);
        List<Map<String, Object>> otherObjects = jdbc.queryForList("""
                SELECT object_type, COUNT(*) AS object_count
                FROM user_objects
                WHERE object_type NOT IN ('TABLE', 'INDEX')
                GROUP BY object_type ORDER BY object_type
                """);
        List<String> roles = jdbc.queryForList(
                "SELECT granted_role FROM user_role_privs ORDER BY granted_role", String.class);
        List<String> systemPrivileges = jdbc.queryForList(
                "SELECT privilege FROM user_sys_privs ORDER BY privilege", String.class);
        List<Map<String, Object>> receivedObjectPrivileges = jdbc.queryForList("""
                SELECT CASE WHEN owner = USER THEN 'CURRENT_SCHEMA' ELSE 'OTHER_SCHEMA' END AS owner_scope,
                       table_name, privilege, grantable
                FROM user_tab_privs_recd
                WHERE table_name IN ('ACCOUNTS', 'PROFILES', 'PLANS', 'SUBSCRIPTIONS', 'PAYMENTS',
                                     'DM_AGE_RATINGS', 'DM_PROFILE_STATES', 'SEQ_ACCOUNTS', 'SEQ_PROFILES',
                                     'CC_SUBSCRIPTIONS_SEQ', 'CC_PAYMENTS_SEQ')
                ORDER BY owner_scope, table_name, privilege
                """);
        List<Map<String, Object>> grantedObjectPrivileges = jdbc.queryForList("""
                SELECT table_name, privilege, grantable
                FROM user_tab_privs_made
                WHERE table_name IN ('ACCOUNTS', 'PROFILES', 'PLANS', 'SUBSCRIPTIONS', 'PAYMENTS',
                                     'DM_AGE_RATINGS', 'DM_PROFILE_STATES', 'SEQ_ACCOUNTS', 'SEQ_PROFILES',
                                     'CC_SUBSCRIPTIONS_SEQ', 'CC_PAYMENTS_SEQ')
                ORDER BY table_name, privilege
                """);
        List<Map<String, Object>> receivedColumnPrivileges = jdbc.queryForList("""
                SELECT owner, table_name, column_name, grantor, privilege, grantable
                FROM user_col_privs_recd
                ORDER BY owner, table_name, column_name, privilege
                """);

        org.slf4j.LoggerFactory.getLogger(getClass()).info(
                "Read-only Oracle catalog evidence: instance={}, currentSchemaScope={}, tables={}, columns={}, cineConectaColumns={}, constraintsByType={}, cineConectaConstraints={}, businessCheckCounts={}, indexes={}, cineConectaIndexes={}, userSequences={}, visibleReferencedSequences={}, visibleSynonyms={}, otherObjects={}, roles={}, systemPrivileges={}, receivedObjectGrants={}, grantedObjectGrants={}, receivedColumnPrivileges={}",
                instance, currentSchemaScope, tables, columns.size(), cineConectaColumns, constraints, cineConectaConstraints,
                businessCheckCounts, indexes, cineConectaIndexes, sequences, visibleSequences, visibleSynonyms, otherObjects, roles, systemPrivileges,
                receivedObjectPrivileges, grantedObjectPrivileges, receivedColumnPrivileges);
    }
}
