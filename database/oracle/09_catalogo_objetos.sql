-- Catálogo de solo lectura del esquema Oracle actual.
-- Ejecutar conectado al dueño del esquema o a un usuario con visibilidad suficiente.
-- No crea ni modifica objetos, datos, usuarios o privilegios.

SET PAGESIZE 200
SET LINESIZE 240
SET LONG 2000
SET TRIMSPOOL ON
SET FEEDBACK ON

PROMPT === Usuario y contenedor de la sesión ===
SELECT USER AS session_user,
       SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA') AS current_schema,
       SYS_CONTEXT('USERENV', 'DB_NAME') AS database_name,
       SYS_CONTEXT('USERENV', 'CON_NAME') AS container_name
FROM dual;

PROMPT === Tablas ===
SELECT t.table_name, t.tablespace_name, o.status
FROM user_tables t
LEFT JOIN user_objects o
  ON o.object_name = t.table_name
 AND o.object_type = 'TABLE'
ORDER BY t.table_name;

PROMPT === Columnas, tipos y nulabilidad ===
SELECT table_name, column_id, column_name, data_type, data_length,
       data_precision, data_scale, nullable
FROM user_tab_columns
ORDER BY table_name, column_id;

PROMPT === Constraints y columnas ===
SELECT c.table_name, c.constraint_name, c.constraint_type, c.status,
       c.validated, c.r_constraint_name, cc.position, cc.column_name,
       c.search_condition_vc
FROM user_constraints c
LEFT JOIN user_cons_columns cc
  ON cc.constraint_name = c.constraint_name
 AND cc.table_name = c.table_name
WHERE c.constraint_type <> 'C'
   OR c.search_condition_vc IS NOT NULL
ORDER BY c.table_name, c.constraint_name, cc.position;

PROMPT === Índices y columnas ===
SELECT i.table_name, i.index_name, i.uniqueness, i.status,
       ic.column_position, ic.column_name, ie.column_expression
FROM user_indexes i
LEFT JOIN user_ind_columns ic
  ON ic.index_name = i.index_name
 AND ic.table_name = i.table_name
LEFT JOIN user_ind_expressions ie
  ON ie.index_name = ic.index_name
 AND ie.table_name = ic.table_name
 AND ie.column_position = ic.column_position
ORDER BY i.table_name, i.index_name, ic.column_position;

PROMPT === Secuencias ===
SELECT sequence_name, min_value, max_value, increment_by,
       cycle_flag, order_flag, cache_size, last_number
FROM user_sequences
ORDER BY sequence_name;

PROMPT === Secuencias de aplicación referenciadas visibles por nombre ===
SELECT CASE WHEN sequence_owner = SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA')
            THEN 'CURRENT_SCHEMA' ELSE 'OTHER_SCHEMA' END AS owner_scope,
       sequence_name
FROM all_sequences
WHERE sequence_name IN ('SEQ_ACCOUNTS', 'SEQ_PROFILES',
                        'CC_SUBSCRIPTIONS_SEQ', 'CC_PAYMENTS_SEQ')
ORDER BY sequence_name;

PROMPT === Sinónimos de secuencias de aplicación ===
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
ORDER BY synonym_name;

PROMPT === Vistas ===
SELECT view_name, text_length
FROM user_views
ORDER BY view_name;

PROMPT === Triggers ===
SELECT trigger_name, table_name, triggering_event, trigger_type, status
FROM user_triggers
ORDER BY trigger_name;

PROMPT === Procedimientos, funciones y otros objetos de código ===
SELECT name, type, line, text
FROM user_source
ORDER BY name, type, line;

PROMPT === Privilegios de sistema y roles recibidos ===
SELECT privilege, admin_option
FROM user_sys_privs
ORDER BY privilege;

SELECT granted_role, admin_option, default_role
FROM user_role_privs
ORDER BY granted_role;

PROMPT === Privilegios sobre objetos recibidos ===
SELECT owner, table_name, grantor, privilege, grantable
FROM user_tab_privs_recd
ORDER BY owner, table_name, privilege;

PROMPT === Privilegios sobre columnas recibidos ===
SELECT owner, table_name, column_name, grantor, privilege, grantable
FROM user_col_privs_recd
ORDER BY owner, table_name, column_name, privilege;

PROMPT === Privilegios de objetos concedidos por el esquema ===
SELECT grantee, table_name, grantor, privilege, grantable
FROM user_tab_privs_made
ORDER BY grantee, table_name, privilege;

PROMPT === Roles concedidos al usuario actual ===
SELECT granted_role, admin_option, default_role
FROM user_role_privs
ORDER BY granted_role;

PROMPT === Objetos inválidos ===
SELECT object_name, object_type, status
FROM user_objects
WHERE status <> 'VALID'
ORDER BY object_type, object_name;
