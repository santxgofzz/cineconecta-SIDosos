# Catálogo de objetos relacionales

Este inventario distingue objetos definidos en los scripts versionados de los objetos observados en Oracle. Se ejecutó una consulta opt-in y de solo lectura al diccionario el 2026-11-29; el resumen verificable está en `docs/evidencias/oracle/catalogo-esquema-20261129.md`.

| Nombre | Tipo | Propósito/regla | Definición/evidencia |
|---|---|---|---|
| `ACCOUNTS` | Tabla | Titulares y hash de contraseña | `database/oracle/01_schema.sql` |
| `PROFILES` | Tabla | Perfiles, límite por edad/estado y dueño | `database/oracle/01_schema.sql`, `02_constraints.sql` |
| `PLANS` | Tabla | Precio y cupos de perfiles | `database/oracle/01_schema.sql`, `02_constraints.sql` |
| `SUBSCRIPTIONS` | Tabla | Vigencia histórica por cuenta y plan | `database/oracle/01_schema.sql`, `02_constraints.sql` |
| `PAYMENTS` | Tabla | Pago simulado asociado a suscripción | `database/oracle/01_schema.sql`, `02_constraints.sql` |
| `DM_AGE_RATINGS` | Tabla auxiliar | Catálogo de clasificación de edad | `database/oracle/01_schema.sql` |
| `DM_PROFILE_STATES` | Tabla auxiliar | Catálogo de estados de perfil | `database/oracle/01_schema.sql` |
| `DM_AGE_RATINGS_PK` | PRIMARY KEY | Identifica la clasificación de edad | `DM_AGE_RATINGS(ageValue)`; `01_schema.sql` |
| `DM_PROFILE_STATES_PK` | PRIMARY KEY | Identifica el estado del perfil | `DM_PROFILE_STATES(stateCode)`; `01_schema.sql` |
| `ACCOUNTS_PK` | PRIMARY KEY | Identifica una cuenta | `ACCOUNTS(accountId)`; `01_schema.sql` |
| `ACCOUNTS_EMAIL_UK` | UNIQUE | Correo exacto único | `ACCOUNTS(email)`; `01_schema.sql` |
| `PLANS_PK` | PRIMARY KEY | Identifica un plan | `PLANS(planId)`; `01_schema.sql` |
| `PLANS_NAME_UK` | UNIQUE | Nombre exacto de plan único | `PLANS(name)`; `01_schema.sql` |
| `SUBSCRIPTIONS_PK` | PRIMARY KEY | Identifica una suscripción histórica | `SUBSCRIPTIONS(subscriptionId)`; `01_schema.sql` |
| `SUBS_ACCOUNTS_FK` | FOREIGN KEY | Cada suscripción pertenece a una cuenta | `SUBSCRIPTIONS(ACCOUNTS_accountId)` → `ACCOUNTS`; `01_schema.sql` |
| `SUBS_PLANS_FK` | FOREIGN KEY | Cada suscripción conserva el plan contratado | `SUBSCRIPTIONS(PLANS_planId)` → `PLANS`; `01_schema.sql` |
| `PROFILES_PK` | PRIMARY KEY | Identifica un perfil | `PROFILES(profileId)`; `01_schema.sql` |
| `PROFILES_ACCOUNTS_FK` | FOREIGN KEY | Cada perfil pertenece a una cuenta | `PROFILES(ACCOUNTS_accountId)` → `ACCOUNTS`; `01_schema.sql` |
| `PROFILES_AGE_RATINGS_FK` | FOREIGN KEY | Vincula el límite de edad con su catálogo | `PROFILES(DM_AGE_RATINGS_ageValue)`; `01_schema.sql` |
| `PROFILES_STATES_FK` | FOREIGN KEY | Vincula el estado con su catálogo | `PROFILES(DM_PROFILE_STATES_stateCode)`; `01_schema.sql` |
| `PAYMENTS_PK` | PRIMARY KEY | Identifica un pago | `PAYMENTS(paymentId)`; `01_schema.sql` |
| `PAYMENTS_SUBSCRIPTIONS_FK` | FOREIGN KEY | Todo pago refiere a una suscripción existente | `PAYMENTS(SUBSCRIPTIONS_subscriptionId)` → `SUBSCRIPTIONS`; `01_schema.sql` |
| `PROFILES_IS_ACTIVE_CK` | CHECK | Estado activo admite `A` o `I` | `PROFILES(isActive)`; `02_constraints.sql` |
| `PROFILES_STATE_SYNC_CK` | CHECK | `isActive` coincide con el catálogo de estados | `PROFILES(isActive, DM_PROFILE_STATES_stateCode)`; `02_constraints.sql` |
| `PROFILES_AGE_SYNC_CK` | CHECK | La clasificación duplicada coincide con el catálogo | `PROFILES(maxAgeRating, DM_AGE_RATINGS_ageValue)`; `02_constraints.sql` |
| `PLANS_PRICE_CK` | CHECK | El precio no es negativo | `PLANS(price)`; `02_constraints.sql` |
| `PLANS_MAX_PROFILES_CK` | CHECK | Todo plan permite al menos un perfil | `PLANS(maxProfiles)`; `02_constraints.sql` |
| `SUBSCRIPTIONS_WINDOW_CK` | CHECK | La fecha final es posterior a la inicial | `SUBSCRIPTIONS(endsAt, startsAt)`; `02_constraints.sql` |
| `PAYMENTS_AMOUNT_CK` | CHECK | El importe no es negativo | `PAYMENTS(amount)`; `02_constraints.sql` |
| `PAYMENTS_SUBS_UK` | UNIQUE local sin confirmar | Limita pagos por suscripción a cero o uno | Diff preexistente en `01_schema.sql`; no se atribuye a este cambio ni se afirma desplegado |
| `ACCOUNTS_EMAIL_LOWER_UK` | Índice único funcional | Evita correo duplicado ignorando mayúsculas | `database/oracle/02_constraints.sql` |
| `PROFILES_ACC_NAME_UK` | Índice único funcional | Evita nombres de perfil repetidos por cuenta ignorando mayúsculas | `database/oracle/02_constraints.sql` |
| Índices de soporte de PK/UNIQUE | Índices B-tree que respaldan claves | Protegen las claves de constraints; Oracle decide/reutiliza el índice al crear la constraint | Creación implícita en `01_schema.sql`; nombres y estado exactos requieren `USER_INDEXES` |
| `SEQ_ACCOUNTS` | Secuencia | Asignación de IDs de cuenta | `database/oracle/02_constraints.sql` |
| `SEQ_PROFILES` | Secuencia | Asignación de IDs de perfil | `database/oracle/02_constraints.sql` |
| `CC_SUBSCRIPTIONS_SEQ` | Referencia a secuencia | El repositorio de facturación espera IDs de suscripción | Referenciada en Java y script verificador; no se encontró DDL creador |
| `CC_PAYMENTS_SEQ` | Referencia a secuencia | El repositorio de facturación espera IDs de pago | Referenciada en Java y script verificador; no se encontró DDL creador |

## Privilegios y categorías sin implementación encontrada

`database/oracle/07_least_privilege_grants.sql` declara privilegios directos a los nombres de usuario/esquema de ejemplo `CINECONECTA_APP` y `CINECONECTA_OWNER`: `CREATE SESSION`; SELECT sobre catálogos, planes y suscripciones; SELECT/INSERT/UPDATE en cuentas y perfiles; SELECT en `SEQ_ACCOUNTS` y `SEQ_PROFILES`. No crea usuarios ni roles y no declara grants de lectura para `PAYMENTS`, ni privilegios de escritura/secuencias para facturación. El catálogo de solo lectura consulta privilegios directos recibidos y concedidos, grants de columna y roles visibles para distinguir el DDL del estado desplegado.

No se encontraron DDL persistentes para **views, triggers, procedimientos almacenados, funciones almacenadas ni roles**. Los bloques PL/SQL de verificación/prueba son anónimos, no objetos persistentes. El catálogo debe marcar estos tipos como ausentes mientras el diccionario no pruebe lo contrario.

## Estado observado en Oracle

En la conexión verificada aparecen 15 tablas en total: las siete tablas
CineConecta y otras ocho tablas académicas fuera del alcance. Las columnas y
claves principales/foráneas de CineConecta están presentes. Todas las
constraints observadas están habilitadas y validadas, pero las reglas CHECK
funcionales de `02_constraints.sql` no están desplegadas. Tampoco aparecen los
índices funcionales ni `PAYMENTS_SUBS_UK`. `USER_SEQUENCES` está vacío; cuatro
secuencias referenciadas son visibles en otro esquema, sin sinónimos resolubles
desde el esquema actual. El código de facturación debe confirmar cómo resuelve
esos nombres simples. La evidencia detalla el inventario, tipos, nulabilidad,
índices, grants y roles sin divulgar credenciales.

No se encontraron vistas, triggers, procedimientos, funciones, paquetes ni
secuencias propias del esquema consultado. El usuario recibe `CONNECT` y varios
privilegios de creación; se documentan como estado observado, no como política
recomendada para la aplicación.

El script `database/oracle/09_catalogo_objetos.sql` consulta las vistas del
diccionario y no modifica datos, objetos ni privilegios. La prueba
`RelationalObjectCatalogOracleIntegrationTest` repite las consultas relevantes
en modo opt-in. El snapshot describe el entorno al momento de la medición y no
se debe confundir con el DDL del repositorio ni sustituir por mocks o por el
modelo PDF.
