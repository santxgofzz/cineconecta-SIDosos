# Informe de finalización — responsabilidades de Juan Felipe Zuñiga

**Estado:** implementación y benchmarks aislados ejecutados; Quality Gate
**abierto** porque falta probar los informes integrados con las fuentes reales,
consultar el diccionario del Oracle del curso y capturar la interfaz en navegador.

## Resumen

Se corrigieron los filtros temporales a días civiles de Bogotá convertidos a
UTC, la separación de métricas Oracle para evitar fanout, el conteo de
suscripciones que requieren pago, la agregación Mongo de consumo por
suscripción/tipo, la resolución del plan histórico en lotes, los minutos y los
conteos únicos globales. Se añadieron vistas Thymeleaf con barras horizontales,
KPIs, estados, tablas y CSV, además de pruebas automatizadas, modelo/catálogo y
runners reproducibles de benchmark aislado.

## Pruebas ejecutadas

- `mvn -B test`: BUILD SUCCESS, 209 pruebas, 0 fallos, 0 errores, 9 omitidas.
- 14 pruebas nuevas de informes: servicio, contrato SQL, agregación Mongo
  simulada, controlador/autorización, filtros y CSV; 0 fallos.
- 9 omitidas: 6 integraciones Mongo y 3 Oracle preexistentes que necesitan
  variables/instancias de pruebas.
- Parser PowerShell, `node --check` y validación de configuración Compose:
  exitosos.
- Tests MVC/repositorio usan mocks; no se contó ninguno como integración real.
- Arranque de Spring en perfil `shared`: Hikari conectó a Oracle y Hibernate
  validó el esquema sin ejecutar DDL. `MONGO_URI` del `.env` local apuntaba a
  `localhost:27017`; el driver no conectó. El arranque desactivó
  `cineconecta.mongo.ensure-indexes`, por lo que no intentó crear índices.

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
- **MongoDB 8.0.38:** 500.000 sesiones. `executionTimeMillis` de explain
  321→62 ms (-80,69%); mediana de cinco ejecuciones calientes 434→127 ms
  (-70,74%); documentos examinados 500.000→10.290 (-97,94%); llaves
  examinadas 0→10.290. `COLLSCAN` pasó a `IXSCAN` por
  `ix_benchmark_period_subscription_type`. Los 10.290 grupos y 19.144.935
  segundos agregados fueron equivalentes antes/después.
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

1. Actualizar de forma segura el `.env` local con la URI Atlas vigente si se
   requiere probar el informe integrado; no se copiarán credenciales del chat
   al repositorio ni a los logs. El `.env` actual dirige Mongo al loopback.
2. Ejecutar el catálogo SQL de solo lectura en Oracle autorizado y comprobar el
   DDL del esquema desplegado.
3. Santiago debe confirmar si los timestamps en el seed significan UTC o
   medianoche de Bogotá y alinear los inserts/comentario. No se modificaron sus
   archivos.
4. No existe DDL creador confirmado para `CC_SUBSCRIPTIONS_SEQ` ni
   `CC_PAYMENTS_SEQ`, ni grants de facturación a `PAYMENTS`; Santiago debe
   entregar/confirmar el script.
5. Se conserva sin stage el cambio preexistente `PAYMENTS_SUBS_UK` de
   `database/oracle/01_schema.sql` y el diff ajeno de
   `frontend/package-lock.json`.
6. Falta una captura con navegador; los tests de vista actuales son MockMvc.
7. `DBMS_XPLAN.DISPLAY_CURSOR` no entregó los cursores reales Oracle por el
   privilegio faltante sobre V$; se conservaron los planes estimados.
8. Se pegaron credenciales de bases en el chat; se recomienda rotarlas antes
   de la sustentación y del despliegue.

## Comandos de reproducción

```powershell
mvn -B test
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

## Propuesta de commits

Commits propios existentes: `e3aa8f8`, `ddf944d`, `457f165`, `489caf9` y
`32bd716`. El cierre agrega `perf: record isolated Oracle and MongoDB benchmark
results` y `docs: update final benchmark evidence and rubric traceability`.
Los cambios preexistentes en `database/oracle/01_schema.sql` y
`frontend/package-lock.json` quedan fuera. No se hizo push ni merge.
