# Scripts Oracle

Los scripts operativos para el esquema de curso deben ejecutarse con autorización
y en el esquema dueño adecuado. El perfil Spring `shared` usa `ddl-auto: validate`;
la aplicación no crea ni modifica tablas al arrancar.

Orden habitual en un esquema vacío de desarrollo/prueba:

1. `01_schema.sql`: siete tablas, columnas, claves primarias/foráneas y UNIQUE
   de correo/nombre de plan.
2. `02_constraints.sql`: checks de dominio, índices funcionales y secuencias
   `SEQ_ACCOUNTS` / `SEQ_PROFILES`.
3. `subscriptions/01_reglas_facturacion.sql`: reglas idempotentes de facturación,
   como máximo un pago por suscripción, referencia única y secuencias para
   suscripciones/pagos. Requiere que las tablas del paso 1 existan.
4. `03_seed.sql`: datos sintéticos; ejecutar solo una vez en una base de prueba.
5. `07_least_privilege_grants.sql`: permisos directos al usuario de aplicación,
   después de sustituir los propietarios de ejemplo según el curso.

`subscriptions/06_auditoria_previa.sql` y `07_evidencia_integridad.sql` inspeccionan
registros/constraints antes y después. No correr las pruebas Oracle de facturación
contra un esquema compartido de otros usuarios: crean y limpian fixtures propios.

## Consulta administrativa

`06_report_ingresos_y_suscripciones_por_plan.sql` recibe `:fecha_inicio` y
`:fecha_fin` en `[inicio, fin)`. La aplicación usa CTE separadas para agregar pagos
por `paidAt` y adquisiciones pagadas por `startsAt`, evitando fanout de joins.
La documentación de integración poliglota y los filtros están en
`src/main/java/co/edu/icesi/cineconecta/report/README.md`.

## Benchmarks

El benchmark Oracle reproducible está en `database/oracle/benchmark/README.md`.
Usa Oracle local efímero y no apunta al esquema ESTUD. `EXPLAIN PLAN` estuvo
disponible; `DBMS_XPLAN.DISPLAY_CURSOR` no lo estuvo por privilegios V$. Los datos,
planes y limitaciones están en `docs/evidencias/benchmarks/`. Las mediciones de
PostgreSQL son históricas y complementarias, no sustituyen al benchmark Oracle.