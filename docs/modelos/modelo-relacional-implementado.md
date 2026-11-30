# Modelo relacional implementado de CineConecta

**Fuentes del modelo:** `database/oracle/01_schema.sql`, `02_constraints.sql`,
`subscriptions/01_reglas_facturacion.sql` y `07_least_privilege_grants.sql` en la
rama integrada con `origin/develop` (`852f4f0`). El diccionario del servidor se
volvió a consultar en modo de solo lectura después de integrar `develop`; sus
desviaciones respecto a estas fuentes se detallan en el apartado de estado Oracle.

El PDF del profesor conserva el modelo conceptual de cinco tablas. El DDL añade
los catálogos auxiliares `DM_AGE_RATINGS` y `DM_PROFILE_STATES`. En el DDL actual
`PROFILES` guarda `maxAgeRating` e `isActive` directamente como claves foráneas;
no duplica esos datos en columnas adicionales. El modelo fuente suma 28 columnas
entre las siete tablas.

## Relaciones y cardinalidades

```mermaid
erDiagram
  ACCOUNTS ||--o{ PROFILES : owns
  ACCOUNTS ||--o{ SUBSCRIPTIONS : acquires
  PLANS ||--o{ SUBSCRIPTIONS : selected_by
  DM_AGE_RATINGS ||--o{ PROFILES : classifies
  DM_PROFILE_STATES ||--o{ PROFILES : describes
  SUBSCRIPTIONS ||--o| PAYMENTS : may_have
```

Cada perfil, suscripción y pago debe apuntar a su padre. La regla de facturación
`UK_CC_PAY_SUB` limita una suscripción a cero o un pago. El servicio transaccional
inserta suscripción y pago juntos al confirmar una compra; el DDL no obliga a que
toda suscripción histórica tenga pago.

## Tablas y columnas

En estos scripts todas las columnas son `NOT NULL`. Oracle representa `INTEGER`
como `NUMBER(38,0)` y los timestamps sin zona como `TIMESTAMP(6)`.

### ACCOUNTS

| Columna | Tipo | Clave o regla |
|---|---|---|
| `accountId` | `INTEGER` | PK `ACCOUNTS_PK` |
| `fullName` | `VARCHAR2(150)` | — |
| `email` | `VARCHAR2(254)` | UNIQUE `ACCOUNTS_EMAIL_UK`; índice funcional adicional por `LOWER(email)` |
| `passwordHash` | `VARCHAR2(255)` | Hash, no contraseña en claro |
| `createdAt` | `TIMESTAMP` | — |

### PROFILES

| Columna | Tipo | Clave o regla |
|---|---|---|
| `profileId` | `INTEGER` | PK `PROFILES_PK` |
| `name` | `VARCHAR2(60)` | Índice único funcional por cuenta y `LOWER(name)` |
| `maxAgeRating` | `INTEGER` | FK `PROFILES_AGE_RATINGS_FK` → `DM_AGE_RATINGS.ageValue` |
| `isActive` | `CHAR(1)` | FK `PROFILES_STATES_FK` → `DM_PROFILE_STATES.stateCode`; CHECK `PROFILES_IS_ACTIVE_CK` (`A`/`I`) |
| `ACCOUNTS_accountId` | `INTEGER` | FK `PROFILES_ACCOUNTS_FK` → `ACCOUNTS.accountId` |

### PLANS

| Columna | Tipo | Clave o regla |
|---|---|---|
| `planId` | `INTEGER` | PK `PLANS_PK` |
| `price` | `NUMBER(12,2)` | CHECK no negativo |
| `maxProfiles` | `INTEGER` | CHECK mayor o igual a 1 |
| `name` | `VARCHAR2(60)` | UNIQUE `PLANS_NAME_UK` |

### SUBSCRIPTIONS

| Columna | Tipo | Clave o regla |
|---|---|---|
| `subscriptionId` | `INTEGER` | PK `SUBSCRIPTIONS_PK` |
| `startsAt` | `TIMESTAMP` | Inicio de vigencia |
| `endsAt` | `TIMESTAMP` | Posterior a `startsAt`; compra de facturación exige exactamente 30 días |
| `ACCOUNTS_accountId` | `INTEGER` | FK `SUBS_ACCOUNTS_FK` |
| `PLANS_planId` | `INTEGER` | FK `SUBS_PLANS_FK`; conserva el plan histórico |

### PAYMENTS

| Columna | Tipo | Clave o regla |
|---|---|---|
| `paymentId` | `INTEGER` | PK `PAYMENTS_PK` |
| `paidAt` | `TIMESTAMP` | Fecha usada por el informe de ingresos |
| `amount` | `NUMBER(12,2)` | CHECK no negativo |
| `reference` | `VARCHAR2(1200)` | UNIQUE `UK_CC_PAY_REFERENCE` en reglas de facturación |
| `SUBSCRIPTIONS_subscriptionId` | `INTEGER` | FK `PAYMENTS_SUBSCRIPTIONS_FK`; UNIQUE `UK_CC_PAY_SUB` limita a un pago por suscripción |

### Catálogos auxiliares

| Tabla | Columnas | Clave |
|---|---|---|
| `DM_AGE_RATINGS` | `ageValue INTEGER`, `label VARCHAR2(60)` | PK `DM_AGE_RATINGS_PK` |
| `DM_PROFILE_STATES` | `stateCode CHAR(1)`, `description VARCHAR2(60)` | PK `DM_PROFILE_STATES_PK` |

## Restricciones, índices y secuencias definidas

- `01_schema.sql`: las siete tablas, PK, FK, `ACCOUNTS_EMAIL_UK` y
  `PLANS_NAME_UK`.
- `02_constraints.sql`: `ACCOUNTS_EMAIL_LOWER_UK`, `PROFILES_ACC_NAME_UK`,
  `PROFILES_IS_ACTIVE_CK`, checks de precio, cupos, ventana y monto, y
  `SEQ_ACCOUNTS`/`SEQ_PROFILES`.
- `subscriptions/01_reglas_facturacion.sql`: de forma idempotente,
  `CK_CC_PLANS_PRICE`, `CK_CC_PLANS_PROFILES`, `CK_CC_SUBS_DATES`,
  `CK_CC_SUBS_30_DAYS`, `CK_CC_PAY_AMOUNT`, `UK_CC_PAY_SUB`,
  `UK_CC_PAY_REFERENCE`, `CC_SUBSCRIPTIONS_SEQ` y `CC_PAYMENTS_SEQ`.
- El script de reglas de facturación repite bajo nombres `CK_CC_*` varios checks
  que `02_constraints.sql` ya declara. Son restricciones equivalentes y
  potencialmente redundantes; Santiago debe elegir una fuente canónica antes de
  aplicar ambos scripts en el mismo esquema.
- Las secuencias de facturación se crean después del máximo ID existente,
  comenzando como mínimo en 100000. Esto evita colisionar con las semillas 1–21.

## Diferencias respecto al modelo del profesor

1. Se conservan `ACCOUNTS`, `PROFILES`, `PLANS`, `SUBSCRIPTIONS` y `PAYMENTS`.
2. Se documentan los catálogos de edad y estado que ya están en el DDL.
3. `PROFILES` usa directamente `maxAgeRating` e `isActive` como FKs; el DDL
   integrado eliminó las columnas duplicadas y los checks de sincronización.
4. Se agregan checks de dominio, unicidad de correo/nombre, referencias de pago,
   máximo un pago por suscripción y secuencias de generación de IDs.
5. La integridad de períodos no superpuestos se aplica en el servicio y sus
   transacciones; no hay constraint que prohíba solapamientos entre filas.

## Estado observado en Oracle

Después de integrar `develop`, `RelationalObjectCatalogOracleIntegrationTest`
volvió a consultar el esquema `ESTUD` en solo lectura con el perfil `shared`.
Encontró 15 tablas del esquema (siete CineConecta), 30 columnas CineConecta y
ningún cambio respecto a las principales diferencias estructurales conocidas:
`PROFILES` aún conserva sus dos columnas duplicadas y las FKs apuntan a ellas,
no a los campos directos `maxAgeRating`/`isActive` del DDL actual. Tampoco se
encontraron checks funcionales, unicidades de pago, índices funcionales o
secuencias propias. Las secuencias de aplicación visibles pertenecen a otro
owner y no tienen sinónimos observados.

Esto prueba que el código y los scripts de `develop` sí incluyen la corrección,
pero el esquema Oracle compartido no la tiene aplicada por completo. Aponza
documenta el flujo E2E con `ddl-auto: validate` y escrituras, pero ese flujo no
actualiza el DDL ni sustituye el inventario `USER_*`. No se aplicaron cambios al
esquema. El detalle reproducible y de solo lectura está en
[`catalogo-post-develop-20261129.md`](../evidencias/oracle/catalogo-post-develop-20261129.md);
el snapshot previo se conserva en
[`catalogo-esquema-20261129.md`](../evidencias/oracle/catalogo-esquema-20261129.md).
