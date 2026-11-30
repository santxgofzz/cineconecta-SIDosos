# Catálogo de objetos relacionales

Este catálogo separa la definición del código versionado del estado observado en
Oracle. La definición actual corresponde a `origin/develop` integrado en
`fix/reports-benchmarks-documentation` (`852f4f0`). El inventario de diccionario
post-develop se ejecutó en modo de solo lectura el 2026-11-29; sus diferencias
con el DDL quedan documentadas y no se presume que los scripts estén desplegados.

## Tablas

| Nombre | Tipo | Propósito | Definición |
|---|---|---|---|
| `ACCOUNTS` | Tabla | Titulares y hashes de contraseña | `database/oracle/01_schema.sql` |
| `PROFILES` | Tabla | Perfiles, edad, estado y cuenta dueña | `01_schema.sql`; FKs directas a catálogos |
| `PLANS` | Tabla | Precio y capacidad del plan | `01_schema.sql`, `02_constraints.sql` |
| `SUBSCRIPTIONS` | Tabla | Historial de plan y vigencia | `01_schema.sql`, `02_constraints.sql`, `subscriptions/01_reglas_facturacion.sql` |
| `PAYMENTS` | Tabla | Pago vinculado a la suscripción | `01_schema.sql`, `02_constraints.sql`, `subscriptions/01_reglas_facturacion.sql` |
| `DM_AGE_RATINGS` | Tabla auxiliar | Clasificaciones permitidas | `01_schema.sql` |
| `DM_PROFILE_STATES` | Tabla auxiliar | Estados permitidos (`A`, `I`) | `01_schema.sql` |

Las columnas, tipos y nulabilidad se detallan en
[`modelo-relacional-implementado.md`](modelo-relacional-implementado.md).

## Constraints, índices y secuencias

| Nombre | Tipo | Regla | Fuente |
|---|---|---|---|
| `DM_AGE_RATINGS_PK`, `DM_PROFILE_STATES_PK` | PK | Identidad de catálogos | `01_schema.sql` |
| `ACCOUNTS_PK`, `PROFILES_PK`, `PLANS_PK`, `SUBSCRIPTIONS_PK`, `PAYMENTS_PK` | PK | Identidad de entidades | `01_schema.sql` |
| `ACCOUNTS_EMAIL_UK`, `PLANS_NAME_UK` | UNIQUE | Correo y nombre exactos únicos | `01_schema.sql` |
| `SUBS_ACCOUNTS_FK`, `SUBS_PLANS_FK` | FK | Cuenta y plan históricos de la suscripción | `01_schema.sql` |
| `PROFILES_ACCOUNTS_FK`, `PROFILES_AGE_RATINGS_FK`, `PROFILES_STATES_FK` | FK | Titular, clasificación y estado del perfil | `01_schema.sql` |
| `PAYMENTS_SUBSCRIPTIONS_FK` | FK | Pago debe apuntar a una suscripción | `01_schema.sql` |
| `PROFILES_IS_ACTIVE_CK` | CHECK | `isActive` es `A` o `I` | `02_constraints.sql` |
| `PLANS_PRICE_CK`, `PLANS_MAX_PROFILES_CK` | CHECK | Precio no negativo y capacidad mínima 1 | `02_constraints.sql` |
| `SUBSCRIPTIONS_WINDOW_CK` | CHECK | `endsAt > startsAt` | `02_constraints.sql` |
| `PAYMENTS_AMOUNT_CK` | CHECK | Monto no negativo | `02_constraints.sql` |
| `CK_CC_PLANS_PRICE`, `CK_CC_PLANS_PROFILES`, `CK_CC_SUBS_DATES`, `CK_CC_SUBS_30_DAYS`, `CK_CC_PAY_AMOUNT` | CHECK | Reglas de facturación; incluye períodos de exactamente 30 días | `subscriptions/01_reglas_facturacion.sql` |
| `UK_CC_PAY_SUB` | UNIQUE | Máximo un pago por suscripción | `subscriptions/01_reglas_facturacion.sql` |
| `UK_CC_PAY_REFERENCE` | UNIQUE | Referencia de pago no reutilizable | `subscriptions/01_reglas_facturacion.sql` |
| `ACCOUNTS_EMAIL_LOWER_UK` | Índice único funcional | Correo único sin distinguir mayúsculas | `02_constraints.sql` |
| `PROFILES_ACC_NAME_UK` | Índice único funcional | Nombre único por cuenta sin distinguir mayúsculas | `02_constraints.sql` |
| `SEQ_ACCOUNTS`, `SEQ_PROFILES` | Secuencia | IDs para cuenta y perfil | `02_constraints.sql` |
| `CC_SUBSCRIPTIONS_SEQ`, `CC_PAYMENTS_SEQ` | Secuencia | IDs de suscripción y pago después del máximo registrado | `subscriptions/01_reglas_facturacion.sql` |

El índice físico que respalda una PK/UNIQUE puede ser gestionado por Oracle.
Los nombres y estados físicos deben confirmarse con `USER_INDEXES`; el DDL por sí
solo no prueba el despliegue. Los scripts generales y de facturación declaran
checks equivalentes bajo nombres diferentes para precio, capacidad, ventana y
monto. Esa redundancia de definición debe consolidarse con Santiago.

## Objetos ausentes o no definidos como objetos persistentes

- No hay DDL de vistas, triggers, procedimientos almacenados, funciones
  almacenadas, paquetes ni `CREATE ROLE` en estos scripts.
- `07_least_privilege_grants.sql` declara grants directos a los nombres de
  ejemplo `CINECONECTA_APP`/`CINECONECTA_OWNER`; no crea esos usuarios ni roles.
  Incluye sesión, lectura de catálogos, permisos de operación de cuenta/perfil,
  lectura e inserción transaccional de suscripciones/pagos y lectura de
  secuencias. El script debe revisarse contra los propietarios reales antes de
  ejecutarlo.
- Los bloques PL/SQL de auditoría y pruebas son anónimos; no son procedimientos
  persistentes.

## Evidencia de existencia

El test `RelationalObjectCatalogOracleIntegrationTest` lee `USER_*`/`ALL_*` sin
modificar el esquema. Se repitió después de integrar `develop`, con el perfil
`shared`, contra Oracle `ESTUD/ESTUD`: 15 tablas en el esquema consultado (siete
CineConecta y ocho académicas). Se confirmó que el DDL integrado aún no está
desplegado por completo: las columnas redundantes de `PROFILES` permanecen,
faltan checks funcionales e índices funcionales, no se encontraron las reglas
UNIQUE de pagos ni secuencias propias. Las cuatro secuencias conocidas son
visibles en otro owner; no se observaron sinónimos. Santiago debe coordinar la
alineación; este catálogo no ejecutó DDL.

La evidencia previa al merge se conserva en
[`catalogo-esquema-20261129.md`](../evidencias/oracle/catalogo-esquema-20261129.md).
El resultado verificado después de `develop` está en
[`catalogo-post-develop-20261129.md`](../evidencias/oracle/catalogo-post-develop-20261129.md).
