# Informe de finalización — responsabilidades de Juan Felipe Zuñiga

**Estado:** implementación, benchmarks aislados, informes, capturas y catálogo
Oracle verificados; Quality Gate **abierto** por referencias de suscripción sin
resolver y reglas/secuencias Oracle no alineadas con el DDL.

## Resumen

Se corrigieron los filtros temporales a días civiles de Bogotá convertidos a
UTC, la separación de métricas Oracle para evitar fanout, el conteo de
suscripciones que requieren pago, la agregación Mongo de consumo por
suscripción/tipo, la resolución del plan histórico en lotes, los minutos y los
conteos únicos globales. Se añadieron vistas Thymeleaf con barras horizontales,
KPIs, estados, tablas y CSV, además de pruebas automatizadas, modelo/catálogo y
runners reproducibles de benchmark aislado.

## Pruebas ejecutadas

- `mvn -B test`: BUILD SUCCESS, 249 pruebas, 0 fallos, 0 errores, 20 omitidas.
- 14 pruebas nuevas de informes: servicio, contrato SQL, agregación Mongo
  simulada, controlador/autorización, filtros y CSV; 0 fallos.
- 20 omitidas por opt-in: ocho Mongo, siete Oracle de facturación, una integración
  de ingresos, una lectura del catálogo y tres poliglotas Oracle+Mongo. Las
  integraciones reales de informe descritas en el corte anterior son históricas;
  no se repitieron porque el `.env` local no apunta a Atlas ni activa `shared`.
- `npm.cmd run build`: BUILD SUCCESS, 2.196 módulos transformados.
- `origin/develop` aporta una evidencia E2E Oracle/Atlas de Aponza, pero no valida
  informes ni autenticación administrativa.
- Parser PowerShell, `node --check` y validación de configuración Compose:
  exitosos.
- Tests MVC/repositorio usan mocks; no se cuentan como integración real.
- La prueba de ingresos consultó Oracle: 3 planes, COP 69.900, 1 adquisición,
  0 pagos huérfanos y 0 suscripciones con pagos múltiples en noviembre.
  Verificó filas únicas e igualdad entre totales y filas. La prueba poliglota
  consultó Atlas y Oracle en modo de solo lectura, con creación de índices
  desactivada: 10 grupos, 54 sesiones, 19.525 segundos, 6 perfiles globales y
  2 suscripciones sin plan resoluble. Una segunda prueba poliglota renderizó
  ambas vistas administrativas reales; las capturas revisadas están en
  `output/playwright/`. La revisión móvil a 390 px no encontró desbordamiento
  de página; la tabla se desplaza dentro de su contenedor.
- El catálogo real verificó 7 tablas CineConecta dentro de un esquema con 15
  tablas. Sus PK/FK y UNIQUE básicas están presentes, pero no los checks
  funcionales, índices funcionales ni `PAYMENTS_SUBS_UK` de los scripts.
  `USER_SEQUENCES` no encuentra secuencias propias; los cuatro nombres usados
  por la aplicación son visibles en otro esquema y no tienen sinónimos
  observados. No se probaron con `NEXTVAL` porque eso mutaría contadores.
  Detalle: `docs/evidencias/oracle/catalogo-esquema-20261129.md`.
  El resumen reproducible está en
  [integracion-real-20261129.md](../../evidencias/informes/integracion-real-20261129.md).

## Revalidación de Oracle después de integrar develop

Con `SPRING_PROFILES_ACTIVE=shared` se ejecutaron dos pruebas opt-in de solo
lectura contra Oracle remoto. La prueba de ingresos aprobó y volvió a observar
3 planes, COP 69.900, 1 adquisición, cero pagos huérfanos y cero suscripciones
con más de un pago. La consulta del catálogo también aprobó, pero reveló que el
esquema real conserva las dos columnas redundantes de `PROFILES`, carece de
checks funcionales, reglas UNIQUE de pagos e índices funcionales, y no contiene
secuencias propias. Por tanto, Santiago aún debe coordinar la alineación del
esquema compartido con los scripts de `develop`; no se ejecutó DDL.

El proceso local no tiene URI Atlas ni inicia el perfil `shared` desde `.env`.
No se ejecutaron los tres tests poliglotas posteriores al merge ni se validaron
CSV real o visualizaciones desde un navegador con sesión administrativa. No se
usó Mongo local como sustituto. Ver
[`revalidacion-post-develop-20261129.md`](../../evidencias/informes/revalidacion-post-develop-20261129.md)
y [`catalogo-post-develop-20261129.md`](../../evidencias/oracle/catalogo-post-develop-20261129.md).

## Resultados de bases y benchmarks

Los benchmarks nuevos sí se ejecutaron en contenedores Docker locales
efímeros. No usaron Atlas ni el esquema Oracle compartido.

- **Oracle Free:** 200.000 cuentas, suscripciones y pagos; pagos completos y
  únicos, sin períodos superpuestos. La mediana de cinco ejecuciones pasó de
  70 ms a 60 ms (-14,29%). La variación incluyó 90 ms en una muestra posterior
  a los índices, así que el efecto fue modesto. Ambos `MINUS` devolvieron cero
  diferencias. El plan estimado cambió de full scans a range scans con
  `IX_BENCH_PAY_PAID_SUB_AMT` y `IX_BENCH_SUBS_START_PLAN`. No se pudo leer el
  plan real del cursor: `DBMS_XPLAN.DISPLAY_CURSOR` negó acceso a `V$SESSION`
  incluso en el contenedor después de grants locales. No se reportan lecturas
  lógicas/físicas reales.
- **MongoDB 8.0.38:** 500.000 sesiones, dos corridas. La primera midió explain
  321→62 ms y mediana caliente 434→127 ms; la segunda 158→40 ms y 246→82 ms.
  En ambas los documentos examinados bajaron 500.000→10.290 (-97,94%), las
  llaves pasaron 0→10.290 y `COLLSCAN` pasó a `IXSCAN` con
  `ix_benchmark_period_subscription_type`. Los resultados antes/después fueron
  equivalentes en ambas corridas. La segunda además pasó la fixture Mongo de
  límites: 3 sesiones, 210 segundos y 2 perfiles; se incluyó el inicio exacto
  inferior, se excluyó el superior y se probó una sesión terminada después del
  día local. No se modificó Atlas.
- [JSON, logs, comparación gráfica SVG y límites](../../evidencias/benchmarks/README.md).
- PostgreSQL y las cifras Mongo históricas permanecen como referencias, no
  como resultados de esta ejecución.

## Resultados matemáticos del fixture

`datos-sinteticos-esperados.md` muestra 10 sesiones, 18 550 s
(309,17 min), 3 perfiles globales y plan Básico como mayor consumo. También
registra que el seed Oracle actual marca algunos tiempos a 00:00 sin conversión
desde Bogotá; con el contrato UTC, noviembre produce COP 69 900 y 1 adquisición
en los IDs sintéticos disponibles, mientras el comentario del seed espera
COP 99 800 y 2. El cambio debe coordinarse con Santiago.

## Resultado de informes con fuentes reales

La lectura poliglota para noviembre de 2026 confirmó que el pipeline Mongo y la
resolución de planes históricos se ejecutan de punta a punta. Dos referencias
de `subscriptionId` presentes en las sesiones no resolvieron a un plan en
Oracle. Se muestran como “Sin plan histórico” y forman parte del indicador de
inconsistencias; no se les asignó un plan actual ni se excluyeron en silencio.
Fajardo debe verificar las referencias escritas por Playback y Santiago debe
confirmar el histórico de suscripciones de Oracle antes de cerrar esta
discrepancia.

## Archivos principales

- Informes: servicios, repositorios, DTOs, controladores, templates y
  CSS/JS namespaced dentro de las rutas administrativas.
- Tests: `src/test/java/co/edu/icesi/cineconecta/report/`.
- Modelo/catálogo: `docs/modelos/modelo-relacional-implementado.md`,
  `docs/modelos/catalogo-relacional.md`,
  `database/oracle/09_catalogo_objetos.sql`.
- Benchmarks: `compose.yaml`, scripts `database/oracle/benchmark/`,
  `database/mongodb/benchmark/`, y renderer SVG.
- Trazabilidad y sustentación: documentos hermanos en
  `docs/specs/juan-felipe/`, README y reflexión de IA.

## Dependencias y riesgos pendientes

1. Reconciliar las dos referencias huérfanas del período de prueba: Fajardo
   confirma los `subscriptionId` guardados en sesiones; Santiago confirma que
   esos IDs existen y conservan suscripciones/planes en Oracle.
2. Santiago debe confirmar el despliegue de reglas CHECK, índices funcionales y
   unicidad de pago, y verificar cómo se resuelven los cuatro nombres de
   secuencias visibles fuera del esquema.
3. Santiago debe confirmar si los timestamps en el seed significan UTC o
   medianoche de Bogotá y alinear los inserts/comentario. No se modificaron sus
   archivos.
4. No existe DDL creador confirmado localmente para `CC_SUBSCRIPTIONS_SEQ` ni
   `CC_PAYMENTS_SEQ`. Oracle reporta privilegios directos de lectura/escritura
   sobre nombres de tablas y secuencias de otro esquema, pero no sinónimos para
   las secuencias; Santiago debe confirmar la resolución y el despliegue.
5. Se conserva sin stage el cambio preexistente `PAYMENTS_SUBS_UK` de
   `database/oracle/01_schema.sql` y el diff ajeno de
   `frontend/package-lock.json`.
6. Las capturas con navegador reflejan los datos compartidos consultados el
   2026-11-29; repetirlas si cambian las fuentes antes de la sustentación.
7. `DBMS_XPLAN.DISPLAY_CURSOR` no entregó los cursores reales Oracle por el
   privilegio faltante sobre V$; se conservaron los planes estimados.
8. Para cerrar informes integrados faltan variables Atlas/shared en el proceso y
   una sesión administrativa de navegador; las dos ejecuciones Oracle de esta
   revisión fueron limitadas a lecturas.

## Comandos de reproducción

```powershell
mvn -B test
powershell -NoProfile -Command "$env:RUN_REPORT_ORACLE_IT='true'; mvn -B -Dtest=PlanRevenueReportOracleIntegrationTest test"
powershell -NoProfile -Command "$env:RUN_REPORT_POLYGLOT_IT='true'; mvn -B -Dtest=ConsumptionReportPolyglotIntegrationTest test"
powershell -NoProfile -Command "$env:ORACLE_READ_TIMEOUT_MS='60000'; $env:RUN_RELATIONAL_CATALOG_ORACLE_IT='true'; mvn -B -Dtest=RelationalObjectCatalogOracleIntegrationTest test"
powershell -NoProfile -ExecutionPolicy Bypass -File database/oracle/benchmark/run-local.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File database/mongodb/benchmark/run-local.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File database/benchmark/render_comparison.ps1
git diff --check
```

## Sustentación individual

- **Ingresos:** las CTE de suscripciones y pagos se agregan por separado para
  prevenir fanout. `EXISTS` prueba que la suscripción tiene un pago, mientras
  que el importe se suma una sola vez por fila de pago según `paidAt`. El
  modelo no dispone de estado transaccional de pago.
- **Consumo:** Mongo reduce sesiones antes de transferir datos, con
  `$sum` para segundos y `$addToSet` para IDs de perfil. El join poliglota no
  es un join remoto: se consulta Oracle por lotes de `subscriptionId`, que
  está guardado al iniciar Playback y conserva el plan histórico.
- **Tiempo:** se elige el día local Bogotá; los extremos se convierten al
  intervalo UTC semiabierto. Oracle `TIMESTAMP` no lleva zona, así que la
  aplicación escribe/lee horas UTC; BSON Date representa instantes UTC.
- **Índices:** `paidAt` y `startsAt` son prefijos Oracle por los predicados de
  rango; las columnas restantes cubren unión, plan e importe. El plan estimado
  sí eligió los dos range scans. Mongo usa `startedAt` como prefijo del rango y
  luego las dimensiones de agrupación. No se alteraron índices compartidos.
- **Planes:** Oracle produjo `EXPLAIN PLAN` estimado antes/después; el cursor
  real no estuvo disponible por permisos en V$ y la limitación queda en el
  JSON. Mongo `explain("executionStats")` sí devolvió docs/keys/time/stages.
  Los resultados funcionales se compararon; la variación temporal de cinco
  muestras se conserva y no se extrapola a producción.

## Commits y estado de publicación

La rama conserva los commits de implementación de informes, pruebas y
benchmarks (`e3aa8f8`, `ddf944d`, `457f165`, `489caf9`, `32bd716`, `abcc9ba`,
`05f18ff`, entre otros). El commit local más reciente integra `origin/develop`
y registra la revalidación; no se hizo push. Los cambios ajenos de
`database/oracle/01_schema.sql` y `frontend/package-lock.json` siguen preservados
en `stash@{0}` y fuera de la rama.
