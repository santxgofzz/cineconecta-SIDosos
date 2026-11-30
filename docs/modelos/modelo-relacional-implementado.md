# Modelo relacional implementado de CineConecta

**Fuente de las definiciones:** DDL del repositorio en `database/oracle/01_schema.sql` y `02_constraints.sql`. Además, se leyó el diccionario del Oracle del curso el 2026-11-29. Las reglas listadas en las tablas siguientes describen el DDL; el snapshot desplegado y sus diferencias se separan al final. El árbol local incluye un cambio sin confirmar que se identifica por separado.

El PDF del profesor sigue siendo la base conceptual. Este documento amplía el diagrama con columnas, tipos Oracle, nulabilidad, restricciones declaradas en los scripts y diferencias comprobadas en el diccionario actual.

En este entorno `INTEGER` se observa en `USER_TAB_COLUMNS` como `NUMBER` de escala cero sin precisión declarada; `TIMESTAMP` como `TIMESTAMP(6)`. No se infieren objetos desplegados solo porque aparezcan en el DDL.

## Diagrama y cardinalidades

```mermaid
erDiagram
  ACCOUNTS ||--o{ PROFILES : owns
  ACCOUNTS ||--o{ SUBSCRIPTIONS : acquires
  PLANS ||--o{ SUBSCRIPTIONS : selects
  DM_AGE_RATINGS ||--o{ PROFILES : classifies
  DM_PROFILE_STATES ||--o{ PROFILES : describes
  SUBSCRIPTIONS ||--o{ PAYMENTS : records
```

En el DDL versionado en `main`, una suscripción puede tener cero o varios pagos porque solo hay una FK de `PAYMENTS` hacia `SUBSCRIPTIONS`. En el árbol de trabajo local existe una restricción `UNIQUE` sin confirmar que limita la relación a cero o un pago. La regla funcional de compra exitosa exige exactamente un pago, pero ninguna de esas relaciones impide suscripciones sin pago por sí sola. La creación del pago y la suscripción se completa dentro de una transacción de aplicación.

## Diccionario de tablas

`INTEGER` es el tipo Oracle `NUMBER(38,0)`. Las tablas declaradas por `01_schema.sql` marcan todas sus columnas como `NOT NULL`.

### ACCOUNTS

| Columna | Tipo Oracle | Nulable | Clave/restricción |
|---|---|---:|---|
| `accountId` | `INTEGER` | No | PK `ACCOUNTS_PK` |
| `fullName` | `VARCHAR2(150)` | No | — |
| `email` | `VARCHAR2(254)` | No | UNIQUE `ACCOUNTS_EMAIL_UK` |
| `passwordHash` | `VARCHAR2(255)` | No | — |
| `createdAt` | `TIMESTAMP` | No | — |

### PROFILES

| Columna | Tipo Oracle | Nulable | Clave/restricción |
|---|---|---:|---|
| `profileId` | `INTEGER` | No | PK `PROFILES_PK` |
| `name` | `VARCHAR2(60)` | No | — |
| `maxAgeRating` | `INTEGER` | No | CHECK `PROFILES_AGE_SYNC_CK` |
| `isActive` | `CHAR(1)` | No | CHECK `PROFILES_IS_ACTIVE_CK`, `PROFILES_STATE_SYNC_CK` |
| `ACCOUNTS_accountId` | `INTEGER` | No | FK `PROFILES_ACCOUNTS_FK` → `ACCOUNTS.accountId` |
| `DM_AGE_RATINGS_ageValue` | `INTEGER` | No | FK `PROFILES_AGE_RATINGS_FK` → `DM_AGE_RATINGS.ageValue` |
| `DM_PROFILE_STATES_stateCode` | `CHAR(1)` | No | FK `PROFILES_STATES_FK` → `DM_PROFILE_STATES.stateCode` |

### PLANS

| Columna | Tipo Oracle | Nulable | Clave/restricción |
|---|---|---:|---|
| `planId` | `INTEGER` | No | PK `PLANS_PK` |
| `price` | `NUMBER(12,2)` | No | CHECK `PLANS_PRICE_CK` |
| `maxProfiles` | `INTEGER` | No | CHECK `PLANS_MAX_PROFILES_CK` |
| `name` | `VARCHAR2(60)` | No | UNIQUE `PLANS_NAME_UK` |

### SUBSCRIPTIONS

| Columna | Tipo Oracle | Nulable | Clave/restricción |
|---|---|---:|---|
| `subscriptionId` | `INTEGER` | No | PK `SUBSCRIPTIONS_PK` |
| `startsAt` | `TIMESTAMP` | No | — |
| `endsAt` | `TIMESTAMP` | No | CHECK `SUBSCRIPTIONS_WINDOW_CK` (`endsAt > startsAt`) |
| `ACCOUNTS_accountId` | `INTEGER` | No | FK `SUBS_ACCOUNTS_FK` → `ACCOUNTS.accountId` |
| `PLANS_planId` | `INTEGER` | No | FK `SUBS_PLANS_FK` → `PLANS.planId` |

### PAYMENTS

| Columna | Tipo Oracle | Nulable | Clave/restricción |
|---|---|---:|---|
| `paymentId` | `INTEGER` | No | PK `PAYMENTS_PK` |
| `paidAt` | `TIMESTAMP` | No | — |
| `amount` | `NUMBER(12,2)` | No | CHECK `PAYMENTS_AMOUNT_CK` |
| `reference` | `VARCHAR2(1200)` | No | Sin UNIQUE en los scripts confirmados |
| `SUBSCRIPTIONS_subscriptionId` | `INTEGER` | No | FK `PAYMENTS_SUBSCRIPTIONS_FK` → `SUBSCRIPTIONS.subscriptionId`; UNIQUE aparece en diff local sin confirmar y no se observó en Oracle |

### Catálogos auxiliares

| Tabla | Columnas | Clave/restricción |
|---|---|---|
| `DM_AGE_RATINGS` | `ageValue INTEGER NOT NULL`, `label VARCHAR2(60) NOT NULL` | PK `DM_AGE_RATINGS_PK` |
| `DM_PROFILE_STATES` | `stateCode CHAR(1) NOT NULL`, `description VARCHAR2(60) NOT NULL` | PK `DM_PROFILE_STATES_PK` |

## Índices y secuencias presentes en scripts

- `ACCOUNTS_EMAIL_LOWER_UK`: índice único funcional de `LOWER(email)`.
- `PROFILES_ACC_NAME_UK`: índice único funcional por cuenta y `LOWER(name)`.
- Claves primarias y UNIQUE declaradas por constraints: Oracle crea/usa índices para aplicarlas; los nombres y estados del catálogo desplegado requieren confirmar con `USER_INDEXES`.
- `SEQ_ACCOUNTS` y `SEQ_PROFILES`: creadas por `02_constraints.sql`.
- No se encontraron índices secundarios B-tree declarados sobre fechas de pagos/suscripciones en el DDL del runtime.
- `CC_SUBSCRIPTIONS_SEQ` y `CC_PAYMENTS_SEQ` se usan desde `JdbcBillingRepository` y se mencionan en `subscriptions/02_verificar_estructura.sql`, pero no se crean en los scripts SQL leídos. `subscriptions/01_reglas_facturacion.sql` está vacío.

## Deltas frente al modelo del profesor

1. Se conservan las cinco tablas de dominio y sus relaciones del modelo relacional original.
2. Se incluyen `DM_AGE_RATINGS` y `DM_PROFILE_STATES`, ya declaradas en el DDL entregado/equipo.
3. `02_constraints.sql` añade controles de dominio para precio, cupos, ventanas, monto y sincronización de columnas redundantes de perfil.
4. Añade unicidad funcional para correo sin distinguir mayúsculas y para nombre de perfil por cuenta.
5. Añade secuencias para IDs de cuenta y perfil.
6. `PAYMENTS_SUBS_UK` existe únicamente en el diff local previo de `01_schema.sql`; no se presenta como cambio confirmado ni como objeto desplegado.
7. Los scripts revisados no declaran UNIQUE para `PAYMENTS.reference`, pese a que documentación de facturación lo describe; no se inventa en este modelo.

## Snapshot desplegado en Oracle — 2026-11-29

La consulta de solo lectura al esquema `ESTUD/ESTUD` encontró las siete tablas
CineConecta, con 30 columnas que coinciden con las tablas del DDL base. También
hay ocho tablas académicas ajenas a CineConecta; no se incluyen en el modelo ni
se modificaron.

El diccionario confirma las PK, FK y UNIQUE de correo y nombre de plan descritas
en la sección de catálogo. No muestra checks de negocio de `02_constraints.sql`,
los índices únicos funcionales ni `PAYMENTS_SUBS_UK`. Solo se observaron índices
PK/UNIQUE de constraints. No hay secuencias propias, vistas, triggers,
procedimientos, funciones ni paquetes; los cuatro nombres de secuencia usados
por el código existen en otro esquema y no tienen sinónimos actuales/públicos
observados. Los grants externos y la necesidad de que Santiago confirme la
resolución de secuencias se documentan sin atribuirlos como objetos locales.

Las 135 constraints que aparecen en el esquema completo están habilitadas y
validadas. De las 96 `CHECK`, las del módulo CineConecta corresponden únicamente
a `NOT NULL`; las reglas funcionales listadas en `02_constraints.sql` no están
presentes en esta instancia.

La evidencia de columnas, índices, grants, roles y ausencia de objetos está en
[`docs/evidencias/oracle/catalogo-esquema-20261129.md`](../evidencias/oracle/catalogo-esquema-20261129.md).
El script `database/oracle/09_catalogo_objetos.sql` y el test opt-in
`RelationalObjectCatalogOracleIntegrationTest` permiten repetir la lectura.
