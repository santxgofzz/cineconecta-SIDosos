# Catálogo Oracle observado — 2026-11-29

Fuente: `RelationalObjectCatalogOracleIntegrationTest`, consulta de solo lectura
de vistas `USER_*` y `ALL_*` en Oracle `ESTUD/ESTUD`. Resultado: 1 prueba,
0 fallos, 0 errores. El resumen no incluye usuario, contraseña, filas de negocio
ni nombres de otros usuarios. No se creó ni alteró ningún objeto.

## Objetos

El esquema visible contiene 15 tablas y 75 columnas. Siete tablas son de
CineConecta: `ACCOUNTS`, `PROFILES`, `PLANS`, `SUBSCRIPTIONS`, `PAYMENTS`,
`DM_AGE_RATINGS` y `DM_PROFILE_STATES`. Las otras ocho (`ACADEMIC_HISTORY`,
`COURSES`, `ENROLLMENTS`, `PREREQUISITES`, `RESERVATION_DETAILS`,
`RESERVATIONS`, `SECTIONS`, `STUDENTS`) pertenecen a otras partes del esquema
compartido y quedan fuera de este módulo. Las siete tablas CineConecta tienen
30 columnas, todas declaradas `NOT NULL`; los tipos, longitudes y escalas
observados coinciden con las tablas del DDL base.

En el conjunto completo del esquema aparecen 135 constraints habilitados y
validados: 15 PK, 15 FK, 9 UNIQUE y 96 constraints `CHECK` (estos últimos
incluyen los `NOT NULL`). En las siete tablas CineConecta se observaron:

- PK de las cinco tablas principales y las dos auxiliares.
- FKs de `PROFILES` a `ACCOUNTS` y los dos catálogos; `SUBSCRIPTIONS` a
  `ACCOUNTS` y `PLANS`; y `PAYMENTS` a `SUBSCRIPTIONS`.
- UNIQUE para `ACCOUNTS.email` y `PLANS.name`.
- Constraints `CHECK` únicamente para nulabilidad. No se observaron los checks
  de precio, cupos, ventana de suscripción, monto ni sincronización de perfil
  de `database/oracle/02_constraints.sql`.
- Nueve índices CineConecta, todos `VALID` y asociados a PK/UNIQUE. No aparecen
  los índices funcionales `ACCOUNTS_EMAIL_LOWER_UK` ni
  `PROFILES_ACC_NAME_UK`, ni `PAYMENTS_SUBS_UK`.

No se encontraron vistas, triggers, procedimientos, funciones, paquetes ni
secuencias en el esquema actual. Sí aparecen cuatro secuencias con esos nombres
en `ALL_SEQUENCES`, bajo otro esquema; no hay sinónimos del esquema actual ni
públicos para esos nombres. Las referencias no se probaron con `NEXTVAL` para
no avanzar contadores. Como el código usa nombres simples (`SEQ_ACCOUNTS`,
`SEQ_PROFILES`, `CC_SUBSCRIPTIONS_SEQ`, `CC_PAYMENTS_SEQ`), Santiago debe
confirmar cómo se resuelven en el entorno de ejecución antes de dar por
verificada la creación de cuentas, perfiles, suscripciones y pagos.

## Roles y privilegios

El usuario conectado recibe el rol `CONNECT` y estos privilegios de sistema:
`CREATE JOB`, `CREATE MATERIALIZED VIEW`, `CREATE PROCEDURE`, `CREATE SEQUENCE`,
`CREATE SESSION`, `CREATE SYNONYM`, `CREATE TABLE`, `CREATE TRIGGER` y
`CREATE VIEW`. `USER_COL_PRIVS_RECD` no devolvió grants de columna. Las vistas
de grants de objetos devuelven entradas para objetos homónimos de otro esquema;
no se confunden con los objetos propios enumerados por `USER_TABLES`.

No se cambiaron roles, privilegios ni objetos. La lista amplia de privilegios
es una observación de la sesión y no una recomendación para concederlos a la
aplicación.

## Diferencias respecto a los scripts

El diccionario confirma la presencia y forma de las siete tablas CineConecta,
pero no confirma que `02_constraints.sql` se haya aplicado. Tampoco confirma
`PAYMENTS_SUBS_UK`, que solo aparece en un cambio local preexistente del archivo
`01_schema.sql` y no se incluyó en estos commits. La ausencia de estas reglas es
una dependencia para Santiago; no se aplicaron cambios al esquema compartido.

La consulta `USER_CONSTRAINTS` demoró más de cinco segundos con el timeout
habitual de la aplicación. El test de catálogo se ejecuta con timeout ampliado
solo en su proceso opt-in. El script SQL complementario
[`09_catalogo_objetos.sql`](../../../database/oracle/09_catalogo_objetos.sql)
permite repetir el inventario con SQL*Plus/SQLcl.
